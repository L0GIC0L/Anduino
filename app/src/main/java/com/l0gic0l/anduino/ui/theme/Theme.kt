package com.l0gic0l.anduino.ui.theme

import android.content.Context
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.l0gic0l.anduino.data.MotionStyle
import com.l0gic0l.anduino.data.ThemeMode
import com.l0gic0l.anduino.data.UiPrefs
import com.l0gic0l.anduino.ui.motion.AnimationSpeed

private val LightColors = lightColorScheme(
    primary = Color(0xFF3A5BA9),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDAE2FF),
    onPrimaryContainer = Color(0xFF001946),
    secondary = Color(0xFF575E71),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDBE2F9),
    onSecondaryContainer = Color(0xFF141B2C),
    tertiary = Color(0xFF8B5000),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDCBE),
    onTertiaryContainer = Color(0xFF2C1600),
    background = Color(0xFFFAF8FF),
    surface = Color(0xFFFAF8FF),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB1C5FF),
    onPrimary = Color(0xFF002C70),
    primaryContainer = Color(0xFF1D438F),
    onPrimaryContainer = Color(0xFFDAE2FF),
    secondary = Color(0xFFBFC6DC),
    onSecondary = Color(0xFF293041),
    secondaryContainer = Color(0xFF3F4759),
    onSecondaryContainer = Color(0xFFDBE2F9),
    tertiary = Color(0xFFFFB870),
    onTertiary = Color(0xFF4A2800),
    tertiaryContainer = Color(0xFF6A3B00),
    onTertiaryContainer = Color(0xFFFFDCBE),
    background = Color(0xFF121318),
    surface = Color(0xFF121318),
)

/**
 * The app's theme as set in Settings, for a whole window. The speed of every
 * animation is set here too.
 */
@Composable
fun AnduinoTheme(prefs: UiPrefs = UiPrefs(), content: @Composable () -> Unit) {
    SideEffect { AnimationSpeed.user = prefs.motionSpeed.factor }
    val dark = when (prefs.theme) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val wallpaper = remember(dark, prefs.dynamicColor, context, LocalConfiguration.current) { if (prefs.dynamicColor) wallpaperScheme(context, dark) else null }
    val scheme = remember(wallpaper, dark, prefs.pureBlack, prefs.accentHue, prefs.palette, prefs.contrast) {
        (wallpaper ?: builtInScheme(dark, prefs.accentHue)).styled(prefs.palette, dark).let { if (dark && prefs.pureBlack) it.blackened() else it }.contrasted(prefs.contrast, dark)
    }
    val corners = prefs.corners.factor
    SystemBarIcons(dark)
    CompositionLocalProvider(LocalPrefs provides prefs, LocalCorners provides corners, LocalDark provides dark) {
        MaterialTheme(
            colorScheme = animateColorScheme(scheme),
            motionScheme = if (prefs.motion == MotionStyle.BOUNCY) MotionScheme.expressive() else MotionScheme.standard(),
            shapes = remember(corners) { scaledShapes(corners) },
            content = content,
        )
    }
}

/** Status and navigation bar icons follow the app's theme, not only the system's. */
@Composable
private fun SystemBarIcons(dark: Boolean) {
    val activity = LocalActivity.current
    DisposableEffect(dark, activity) {
        (activity as? ComponentActivity)?.enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark },
            navigationBarStyle = SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { dark },
        )
        onDispose { }
    }
}

// The default translucent scrims Android uses behind three-button navigation (ARGB).
private const val LIGHT_SCRIM = 0xE6FFFFFF.toInt()
private const val DARK_SCRIM = 0x801B1B1B.toInt()

/** Null where the phone has no colours to give. */
private fun wallpaperScheme(context: Context, dark: Boolean): ColorScheme? =
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) null else if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)

/** The app's own colours, turned to an accent, for phones without wallpaper colours or with them switched off. */
fun builtInScheme(dark: Boolean, accentHue: Float): ColorScheme = (if (dark) DarkColors else LightColors).rotateHue(accentHue)

/** Rounding set in Settings, as a factor on every corner; see [corner]. */
val LocalCorners = staticCompositionLocalOf { 1f }

/** Whether the dark theme is on, whoever chose it. */
val LocalDark = staticCompositionLocalOf { false }

/** The preferences, for parts far below the view model. */
val LocalPrefs = staticCompositionLocalOf { UiPrefs() }

val MonoFamily = FontFamily.Monospace

/** A rounded corner of [size], scaled by the Corners setting. */
@Composable
@ReadOnlyComposable
fun corner(size: Dp): RoundedCornerShape = RoundedCornerShape(size * LocalCorners.current)

/** Material's corner sizes, scaled. */
private fun scaledShapes(factor: Float): Shapes {
    fun r(size: Int) = RoundedCornerShape((size * factor).dp)
    return Shapes(
        extraSmall = r(4), small = r(8), medium = r(12), large = r(16), extraLarge = r(28),
        largeIncreased = r(20), extraLargeIncreased = r(32), extraExtraLarge = r(48),
    )
}

/** The primary colour of the built-in palette turned by [hueShift], for colour swatches. */
fun accentSwatch(hueShift: Float): Color = LightColors.primary.tuned(hueShift, 1.7f)

/** Theme changes fade between colours instead of snapping. */
@Composable
private fun animateColorScheme(target: ColorScheme): ColorScheme {
    val spec = tween<Color>(400)
    @Composable
    fun a(c: Color) = animateColorAsState(c, spec, label = "scheme").value
    return target.copy(
        primary = a(target.primary),
        onPrimary = a(target.onPrimary),
        primaryContainer = a(target.primaryContainer),
        onPrimaryContainer = a(target.onPrimaryContainer),
        secondary = a(target.secondary),
        onSecondary = a(target.onSecondary),
        secondaryContainer = a(target.secondaryContainer),
        onSecondaryContainer = a(target.onSecondaryContainer),
        tertiary = a(target.tertiary),
        onTertiary = a(target.onTertiary),
        tertiaryContainer = a(target.tertiaryContainer),
        onTertiaryContainer = a(target.onTertiaryContainer),
        background = a(target.background),
        onBackground = a(target.onBackground),
        surface = a(target.surface),
        onSurface = a(target.onSurface),
        surfaceVariant = a(target.surfaceVariant),
        onSurfaceVariant = a(target.onSurfaceVariant),
        outline = a(target.outline),
        outlineVariant = a(target.outlineVariant),
        surfaceContainerLowest = a(target.surfaceContainerLowest),
        surfaceContainerLow = a(target.surfaceContainerLow),
        surfaceContainer = a(target.surfaceContainer),
        surfaceContainerHigh = a(target.surfaceContainerHigh),
        surfaceContainerHighest = a(target.surfaceContainerHighest),
        error = a(target.error),
        errorContainer = a(target.errorContainer),
        onErrorContainer = a(target.onErrorContainer),
    )
}
