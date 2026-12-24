package com.l0gic0l.anduino.data

import android.content.SharedPreferences
import androidx.core.content.edit

/*
 * The choices behind the Look and Motion pages of Settings. Each has a label for its button and,
 * where it scales something, the factor.
 */

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** How colorful the theme is. It works on the accent colors and on wallpaper colors alike. */
enum class PaletteStyle(val label: String) { SOFT("Soft"), VIBRANT("Vibrant"), PLAYFUL("Playful"), MONO("Mono") }

/** How far text and outlines stand out from what is behind them. */
enum class Contrast(val label: String, val amount: Float) { NORMAL("Normal", 0f), MEDIUM("Medium", 0.5f), HIGH("High", 1f) }

/** Rounding of cards, tiles and buttons relative to the default. */
enum class Corners(val label: String, val factor: Float) { SHARP("Sharp", 0.25f), SOFT("Soft", 0.6f), ROUND("Round", 1f), EXTRA("Extra", 1.35f) }

/** Material's two motion schemes: one overshoots and settles, the other glides to a stop. */
enum class MotionStyle(val label: String) { BOUNCY("Bouncy"), SMOOTH("Smooth") }

/** Length of every animation relative to the default. */
enum class MotionSpeed(val label: String, val factor: Float) { SLOW("Slow", 1.7f), NORMAL("Normal", 1f), FAST("Fast", 0.6f) }

/**
 * Theme color when wallpaper colors are off: the default blue palette turned round the color wheel.
 * [CUSTOM] turns it by [UiPrefs.customHue] instead.
 */
enum class AccentColor(val label: String, val hueShift: Float) {
    BLUE("Blue", 0f), TEAL("Teal", -48f), GREEN("Green", -92f), ORANGE("Orange", 168f), ROSE("Rose", 118f), PURPLE("Purple", 50f),
    CYAN("Cyan", -28f), LIME("Lime", -130f), AMBER("Amber", -176f), RED("Red", 138f), PINK("Pink", 92f), CUSTOM("Custom", 0f),
}

/** What is chosen in Settings. */
data class UiPrefs(
    // Look
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    /** Black backgrounds in the dark theme. */
    val pureBlack: Boolean = false,
    /** Teal is what Anduino looked like without wallpaper colors before there were accents. */
    val accent: AccentColor = AccentColor.TEAL,
    /** Degrees the default palette is turned by when [accent] is CUSTOM. */
    val customHue: Float = 0f,
    val palette: PaletteStyle = PaletteStyle.VIBRANT,
    val contrast: Contrast = Contrast.NORMAL,
    val corners: Corners = Corners.ROUND,
    // Motion
    val motion: MotionStyle = MotionStyle.BOUNCY,
    val motionSpeed: MotionSpeed = MotionSpeed.NORMAL,
    /** Turns off everything that moves only for its looks. */
    val reduceMotion: Boolean = false,
) {
    val accentHue: Float get() = if (accent == AccentColor.CUSTOM) customHue else accent.hueShift
}

/** Keeps [UiPrefs] in the app's preferences. Something it cannot read, as from a later version, goes back to the default. */
class LookStore(private val file: SharedPreferences) {
    fun load(): UiPrefs {
        // Anduino 0.2 kept these two under other names.
        val d = UiPrefs().let { new ->
            new.copy(theme = ThemeMode.entries.firstOrNull { it.name == file.getString("theme_mode", null) } ?: new.theme, dynamicColor = file.getBoolean("dynamic_color", new.dynamicColor))
        }
        return UiPrefs(
            theme = choice("theme", d.theme), dynamicColor = file.getBoolean(KEY + "dynamicColor", d.dynamicColor),
            pureBlack = file.getBoolean(KEY + "pureBlack", d.pureBlack), accent = choice("accent", d.accent), customHue = file.getFloat(KEY + "customHue", d.customHue),
            palette = choice("palette", d.palette), contrast = choice("contrast", d.contrast), corners = choice("corners", d.corners),
            motion = choice("motion", d.motion), motionSpeed = choice("motionSpeed", d.motionSpeed), reduceMotion = file.getBoolean(KEY + "reduceMotion", d.reduceMotion),
        )
    }

    fun save(p: UiPrefs) = file.edit {
        for ((name, value) in listOf("theme" to p.theme, "accent" to p.accent, "palette" to p.palette, "contrast" to p.contrast, "corners" to p.corners, "motion" to p.motion, "motionSpeed" to p.motionSpeed)) {
            putString(KEY + name, value.name)
        }
        putBoolean(KEY + "dynamicColor", p.dynamicColor)
        putBoolean(KEY + "pureBlack", p.pureBlack)
        putBoolean(KEY + "reduceMotion", p.reduceMotion)
        putFloat(KEY + "customHue", p.customHue)
    }

    private inline fun <reified T : Enum<T>> choice(name: String, default: T): T =
        file.getString(KEY + name, null)?.let { saved -> enumValues<T>().firstOrNull { it.name == saved } } ?: default

    private companion object {
        const val KEY = "look_"
    }
}
