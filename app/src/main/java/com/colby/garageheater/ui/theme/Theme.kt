package com.colby.garageheater.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import kotlin.math.pow

/** The app's original warm heater orange; the default accent. */
val DefaultAccent = Color(0xFFEF6C00)

// Neutral chrome (backgrounds, surfaces, text) stays accent-independent,
// so any accent the user picks keeps readable contrast against it.
private val LightNeutral = lightColorScheme(
    background = Color(0xFFFFFDF7),
    surface = Color(0xFFFFFDF7),
    onBackground = Color(0xFF1C1B1F),
    onSurface = Color(0xFF1C1B1F)
)

private val DarkNeutral = darkColorScheme(
    background = Color(0xFF171212),
    surface = Color(0xFF211B1B),
    onBackground = Color(0xFFECE1DF),
    onSurface = Color(0xFFECE1DF)
)

/** sRGB channel -> linear light value. */
private fun linear(v: Float): Double {
    val c = v.toDouble()
    return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
}

/** Relative luminance (Rec. 709) in 0..1. */
private fun luminance(c: Color): Double =
    0.2126 * linear(c.red) + 0.7152 * linear(c.green) + 0.0722 * linear(c.blue)

/**
 * Readable ink for any fill: picks white or dark ink, whichever wins on
 * WCAG contrast ratio, so mid-tone accents (orange, indigo…) get dark ink
 * and dark accents get white instead of a fixed luminance guess.
 */
fun onColorFor(bg: Color): Color {
    val l = luminance(bg)
    val contrastWhite = 1.05 / (l + 0.05)
    val contrastBlack = (l + 0.05) / 0.05
    return if (contrastWhite >= contrastBlack) Color(0xFFFFFFFF) else Color(0xFF1C1B1F)
}

/** Linear interpolation between two colors (factor 0 = a, 1 = b). */
private fun blend(a: Color, b: Color, f: Float): Color = Color(
    a.red + (b.red - a.red) * f,
    a.green + (b.green - a.green) * f,
    a.blue + (b.blue - a.blue) * f,
    a.alpha + (b.alpha - a.alpha) * f
)

/** Lift an accent in dark mode so it pops against dark surfaces. */
private fun brightenForDark(c: Color) = blend(c, Color(0xFFFFFFFF), 0.25f)

/** Pack a Color into the ARGB int form used for persistence. */
fun argbOf(c: Color): Int {
    val a = (c.alpha * 255f + 0.5f).toInt()
    val r = (c.red * 255f + 0.5f).toInt()
    val g = (c.green * 255f + 0.5f).toInt()
    val b = (c.blue * 255f + 0.5f).toInt()
    return (a shl 24) or (r shl 16) or (g shl 8) or b
}

/** Rotate a color's hue, keeping saturation and brightness. */
private fun rotateHue(c: Color, degrees: Float): Color {
    val max = maxOf(c.red, c.green, c.blue)
    val min = minOf(c.red, c.green, c.blue)
    val delta = max - min
    val hue = when {
        delta == 0f -> 0f
        max == c.red -> 60f * (((c.green - c.blue) / delta) % 6f)
        max == c.green -> 60f * (((c.blue - c.red) / delta) + 2f)
        else -> 60f * (((c.red - c.green) / delta) + 4f)
    }
    val sat = if (max == 0f) 0f else delta / max
    val shifted = ((hue + degrees) % 360f + 360f) % 360f
    return Color.hsv(shifted, sat, max)
}

/**
 * Build a Material3 scheme from one user-chosen accent.
 *
 * Smart-derivation rules:
 *  - primary = the accent (brightened in dark mode so it pops);
 *  - secondary = its hue complement, the contrasting accent used for
 *    secondary highlights and the outdoor/forecast chart line;
 *  - tertiary = hue rotated toward the warm side, used for the heating
 *    glow and "active" accents so heat still reads as heat;
 *  - every chromatic slot gets a luminance-chosen on-color and a
 *    container blended toward the mode's background;
 *  - neutrals (background, surface, text, surfaceVariant, outline) are
 *    left at the mode defaults, so contrast never breaks whatever the
 *    accent is.
 */
fun accentColorScheme(accent: Color, dark: Boolean): ColorScheme {
    val primary = if (dark) brightenForDark(accent) else accent
    val secondary = rotateHue(primary, 180f)
    val tertiary = rotateHue(primary, -30f)

    val bg = if (dark) DarkNeutral.background else LightNeutral.background

    val pContainer = blend(primary, bg, if (dark) 0.70f else 0.80f)
    val sContainer = blend(secondary, bg, if (dark) 0.75f else 0.80f)
    val tContainer = blend(tertiary, bg, if (dark) 0.75f else 0.80f)

    return if (dark) darkColorScheme(
        primary = primary, onPrimary = onColorFor(primary),
        primaryContainer = pContainer, onPrimaryContainer = onColorFor(pContainer),
        secondary = secondary, onSecondary = onColorFor(secondary),
        secondaryContainer = sContainer, onSecondaryContainer = onColorFor(sContainer),
        tertiary = tertiary, onTertiary = onColorFor(tertiary),
        tertiaryContainer = tContainer, onTertiaryContainer = onColorFor(tContainer),
        background = DarkNeutral.background,
        surface = DarkNeutral.surface,
        onBackground = DarkNeutral.onBackground,
        onSurface = DarkNeutral.onSurface
    ) else lightColorScheme(
        primary = primary, onPrimary = onColorFor(primary),
        primaryContainer = pContainer, onPrimaryContainer = onColorFor(pContainer),
        secondary = secondary, onSecondary = onColorFor(secondary),
        secondaryContainer = sContainer, onSecondaryContainer = onColorFor(sContainer),
        tertiary = tertiary, onTertiary = onColorFor(tertiary),
        tertiaryContainer = tContainer, onTertiaryContainer = onColorFor(tContainer),
        background = LightNeutral.background,
        surface = LightNeutral.surface,
        onBackground = LightNeutral.onBackground,
        onSurface = LightNeutral.onSurface
    )
}

@Composable
fun GarageHeaterTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    accent: Color = DefaultAccent,
    followSystem: Boolean = false,
    content: @Composable () -> Unit
) {
    val colors = if (followSystem && Build.VERSION.SDK_INT >= 31) {
        // Material You: the phone's wallpaper palette drives every slot.
        val ctx = LocalContext.current
        if (darkTheme) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    } else {
        accentColorScheme(accent, darkTheme)
    }
    MaterialTheme(colorScheme = colors, content = content)
}