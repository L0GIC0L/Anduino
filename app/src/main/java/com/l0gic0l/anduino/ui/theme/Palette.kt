package com.l0gic0l.anduino.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.l0gic0l.anduino.data.Contrast
import com.l0gic0l.anduino.data.PaletteStyle
import kotlin.math.pow

/**
 * This colour turned [degrees] round the colour wheel and made more or less vivid, keeping its
 * luminance. [vividness] 1 leaves the saturation alone, 0 gives grey and 2 pushes it towards pure
 * colour. Contrast depends only on luminance, so every pair in the scheme keeps the contrast it was
 * made with: a teal at the blue's brightness would be far lighter, too light for white text.
 */
fun Color.tuned(degrees: Float = 0f, vividness: Float = 1f): Color {
    val max = maxOf(red, green, blue)
    val min = minOf(red, green, blue)
    val delta = max - min
    if (delta < 1e-4f || (degrees == 0f && vividness == 1f)) return this
    val hue = when (max) {
        red -> 60f * (((green - blue) / delta) % 6f)
        green -> 60f * ((blue - red) / delta + 2f)
        else -> 60f * ((red - green) / delta + 4f)
    }
    val h = ((hue + degrees) % 360f + 360f) % 360f
    val saturation = (1f - (1f - delta / max).pow(vividness)).coerceIn(0f, 1f)
    val target = luminance()
    fun at(value: Float) = Color.hsv(h, saturation, value, alpha)
    // A hue darker than this one even at full brightness (a light orange turned blue) is mixed with white instead.
    val brightest = at(1f)
    if (brightest.luminance() < target) return lerp(brightest, Color.White, solve { lerp(brightest, Color.White, it).luminance() < target })
    return at(solve { at(it).luminance() < target })
}

/** The t in [0, 1] where [below] turns false, by bisection; [below] must go from true to false as t grows. */
private inline fun solve(below: (Float) -> Boolean): Float {
    var lo = 0f
    var hi = 1f
    repeat(24) {
        val t = (lo + hi) / 2
        if (below(t)) lo = t else hi = t
    }
    return (lo + hi) / 2
}

/** The scheme with every colour except the error reds passed through [f]. */
private inline fun ColorScheme.map(f: (Color) -> Color) = copy(
    primary = f(primary), onPrimary = f(onPrimary), primaryContainer = f(primaryContainer), onPrimaryContainer = f(onPrimaryContainer),
    inversePrimary = f(inversePrimary),
    secondary = f(secondary), onSecondary = f(onSecondary), secondaryContainer = f(secondaryContainer), onSecondaryContainer = f(onSecondaryContainer),
    tertiary = f(tertiary), onTertiary = f(onTertiary), tertiaryContainer = f(tertiaryContainer), onTertiaryContainer = f(onTertiaryContainer),
    background = f(background), onBackground = f(onBackground), surface = f(surface), onSurface = f(onSurface),
    surfaceVariant = f(surfaceVariant), onSurfaceVariant = f(onSurfaceVariant), surfaceTint = f(surfaceTint),
    outline = f(outline), outlineVariant = f(outlineVariant),
    surfaceBright = f(surfaceBright), surfaceDim = f(surfaceDim),
    surfaceContainerLowest = f(surfaceContainerLowest), surfaceContainerLow = f(surfaceContainerLow), surfaceContainer = f(surfaceContainer),
    surfaceContainerHigh = f(surfaceContainerHigh), surfaceContainerHighest = f(surfaceContainerHighest),
)

/** Every colour of the scheme turned [degrees] round the colour wheel. */
fun ColorScheme.rotateHue(degrees: Float): ColorScheme = if (degrees == 0f) this else map { it.tuned(degrees) }

/** The scheme in a palette style; [dark] says which way containers may move without losing their text. */
fun ColorScheme.styled(style: PaletteStyle, dark: Boolean): ColorScheme = when (style) {
    PaletteStyle.SOFT -> this
    PaletteStyle.MONO -> map { it.tuned(vividness = 0f) }
    PaletteStyle.VIBRANT -> vivid(dark, secondaryTurn = 0f, tertiaryTurn = 0f)
    PaletteStyle.PLAYFUL -> vivid(dark, secondaryTurn = 96f, tertiaryTurn = 24f)
}

private fun ColorScheme.vivid(dark: Boolean, secondaryTurn: Float, tertiaryTurn: Float): ColorScheme {
    val p = primary.tuned(vividness = 1.7f)
    val s = secondary.tuned(secondaryTurn, if (secondaryTurn == 0f) 2.2f else 4.2f)
    val t = tertiary.tuned(tertiaryTurn, 1.4f)
    // Containers take some of their own strong colour, which moves them towards mid grey; the text on
    // them has contrast to spare. Surfaces take a hint of the primary, so cards are not plain grey.
    val c = if (dark) 0.10f else 0.20f
    fun tint(surface: Color, amount: Float) = lerp(surface, p, amount)
    return copy(
        primary = p, secondary = s, tertiary = t, surfaceTint = p,
        primaryContainer = lerp(primaryContainer.tuned(vividness = 1.5f), p, c),
        secondaryContainer = lerp(secondaryContainer.tuned(secondaryTurn, 1.8f), s, c),
        tertiaryContainer = lerp(tertiaryContainer.tuned(tertiaryTurn, 1.5f), t, c),
        onSecondaryContainer = onSecondaryContainer.tuned(secondaryTurn),
        onTertiaryContainer = onTertiaryContainer.tuned(tertiaryTurn),
        background = tint(background, 0.02f), surface = tint(surface, 0.02f),
        surfaceContainerLow = tint(surfaceContainerLow, 0.05f), surfaceContainer = tint(surfaceContainer, 0.06f),
        surfaceContainerHigh = tint(surfaceContainerHigh, 0.07f), surfaceContainerHighest = tint(surfaceContainerHighest, 0.08f),
    )
}

/** Text, outlines and strong colours moved towards black (or white in the dark theme) for more contrast. */
fun ColorScheme.contrasted(level: Contrast, dark: Boolean): ColorScheme {
    val k = level.amount
    if (k == 0f) return this
    val ink = if (dark) Color.White else Color.Black
    fun Color.inked(amount: Float) = lerp(this, ink, amount * k)
    return copy(
        primary = primary.inked(0.35f), secondary = secondary.inked(0.35f), tertiary = tertiary.inked(0.35f), error = error.inked(0.35f),
        onPrimaryContainer = onPrimaryContainer.inked(1f), onSecondaryContainer = onSecondaryContainer.inked(1f),
        onTertiaryContainer = onTertiaryContainer.inked(1f), onErrorContainer = onErrorContainer.inked(1f),
        onSurface = onSurface.inked(1f), onBackground = onBackground.inked(1f), onSurfaceVariant = onSurfaceVariant.inked(0.8f),
        outline = outline.inked(0.55f), outlineVariant = lerp(outlineVariant, outline, 0.8f * k).inked(0.3f),
    )
}

/** Black background and surfaces, keeping the tonal containers so cards and keys still stand out. */
fun ColorScheme.blackened() = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0B0B0D),
    surfaceContainer = Color(0xFF121214),
)
