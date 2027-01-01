package com.l0gic0l.anduino.ui.settings

import android.os.Build
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardTab
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.automirrored.rounded.WrapText
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.InvertColors
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Handyman
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.RoundedCorner
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.l0gic0l.anduino.BuildConfig
import com.l0gic0l.anduino.core.Prefs
import com.l0gic0l.anduino.data.AccentColor
import com.l0gic0l.anduino.data.Contrast
import com.l0gic0l.anduino.data.Corners
import com.l0gic0l.anduino.data.MotionSpeed
import com.l0gic0l.anduino.data.MotionStyle
import com.l0gic0l.anduino.data.PaletteStyle
import com.l0gic0l.anduino.data.ThemeMode
import com.l0gic0l.anduino.data.UiPrefs

/** One setting. The search looks through [title] and [words]. */
internal class SettingRow(val title: String, val words: String, val content: @Composable () -> Unit)

internal class SettingGroup(val title: String?, val rows: List<SettingRow>)

/**
 * One page of Settings: groups of rows, under a [preview] that shows what they do. [turn] is how far
 * round the color wheel the page's colors are from the theme's own.
 */
internal class SettingPage(
    val id: String,
    val title: String,
    val summary: String,
    val icon: ImageVector,
    val turn: Float,
    val preview: (@Composable () -> Unit)? = null,
    val groups: List<SettingGroup>,
)

/** What the rows ask of the screen they are on. */
internal class SettingsActions(
    val prefs: Prefs,
    val saveBoardUrls: (String) -> Unit,
    val fastCompile: (Boolean) -> Unit,
    val disableSeccomp: (Boolean) -> Unit,
    val repairCores: () -> Unit,
    val reinstall: () -> Unit,
    val reset: () -> Unit,
    val shell: @Composable () -> Unit,
)

/** The settings that are not part of the look, as they are now. */
internal class ToolSettings(
    val fontSize: Float, val tabSize: Int, val wordWrap: Boolean, val warnings: String, val verbose: Boolean,
    val boardUrls: String, val fastCompile: Boolean, val disableSeccomp: Boolean,
    /** False while a job runs: nothing may touch the tools then. */
    val idle: Boolean,
)

private class Rows(private val act: SettingsActions) {
    val list = mutableListOf<SettingRow>()

    fun look(change: UiPrefs.() -> UiPrefs) = act.prefs.changeLook(change)

    fun row(title: String, words: String = "", content: @Composable () -> Unit) {
        list += SettingRow(title, words, content)
    }

    fun switch(title: String, subtitle: String?, icon: ImageVector, on: Boolean, enabled: Boolean = true, set: Prefs.(Boolean) -> Unit) =
        row(title, subtitle.orEmpty()) { SwitchRow(title, subtitle, icon, on, enabled) { v -> act.prefs.set(v) } }

    fun <T> choice(
        title: String, icon: ImageVector, options: List<T>, current: T, label: (T) -> String,
        subtitle: String? = null, icons: List<ImageVector>? = null, set: Prefs.(T) -> Unit,
    ) = row(title, subtitle.orEmpty() + " " + options.joinToString(" ", transform = label)) {
        ChoiceRow(title, subtitle, icon, options.map(label), options.indexOf(current), icons) { i -> act.prefs.set(options[i]) }
    }

    fun action(title: String, subtitle: String?, icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) =
        row(title, subtitle.orEmpty()) { ActionRow(title, subtitle, icon, enabled, onClick) }
}

/** Every page with the current values, built again whenever one of them changes. */
internal fun settingsPages(p: UiPrefs, tools: ToolSettings, act: SettingsActions): List<SettingPage> {
    fun group(title: String? = null, build: Rows.() -> Unit) = SettingGroup(title, Rows(act).apply(build).list)
    // Wallpaper colors came with Android 12.
    val hasWallpaper = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    return listOf(
        SettingPage(
            "look", "Look", "Theme, colors, contrast and corners", Icons.Rounded.Palette, 112f, { LookPreview() },
            listOf(
                group("Color") {
                    choice("Theme", Icons.Rounded.BrightnessMedium, ThemeMode.entries, p.theme, { it.name.lowercase().replaceFirstChar(Char::uppercase) },
                        icons = listOf(Icons.Rounded.BrightnessMedium, Icons.Rounded.LightMode, Icons.Rounded.DarkMode)) { changeLook { copy(theme = it) } }
                    if (hasWallpaper) switch("Dynamic color", "Colors from your wallpaper", Icons.Rounded.Wallpaper, p.dynamicColor) { changeLook { copy(dynamicColor = it) } }
                    row("Accent color", AccentColor.entries.joinToString(" ") { it.label } + " hue") {
                        AccentRow(p.accent, p.customHue, enabled = !(p.dynamicColor && hasWallpaper), onPick = { a -> look { copy(accent = a) } }, onHue = { h -> look { copy(customHue = h) } })
                    }
                    choice("Palette", Icons.Rounded.ColorLens, PaletteStyle.entries, p.palette, PaletteStyle::label, "How colorful everything is") { changeLook { copy(palette = it) } }
                    choice("Contrast", Icons.Rounded.Contrast, Contrast.entries, p.contrast, Contrast::label) { changeLook { copy(contrast = it) } }
                    switch("Pure black", "Black background in the dark theme", Icons.Rounded.InvertColors, p.pureBlack) { changeLook { copy(pureBlack = it) } }
                },
                group("Shapes") { choice("Corners", Icons.Rounded.RoundedCorner, Corners.entries, p.corners, Corners::label) { changeLook { copy(corners = it) } } },
            ),
        ),
        SettingPage(
            "motion", "Motion", "Springs, their speed, and less of it all", Icons.Rounded.Animation, 45f, { MotionPreview(p) },
            listOf(
                group {
                    choice("Movement", Icons.Rounded.Gesture, MotionStyle.entries, p.motion, MotionStyle::label, "Springs that overshoot, or glide to a stop") { changeLook { copy(motion = it) } }
                    choice("Speed", Icons.Rounded.Speed, MotionSpeed.entries, p.motionSpeed, MotionSpeed::label) { changeLook { copy(motionSpeed = it) } }
                    switch("Reduce motion", "Turns off everything that moves only for its looks", Icons.Rounded.Animation, p.reduceMotion) { changeLook { copy(reduceMotion = it) } }
                },
            ),
        ),
        SettingPage(
            "editor", "Editor", "Text size, tabs and line wrapping", Icons.Rounded.EditNote, 0f,
            groups = listOf(
                group {
                    row("Font size", "text") { TextSizeRow(tools.fontSize) { act.prefs.editorFontSize.set(it) } }
                    choice("Tab size", Icons.AutoMirrored.Rounded.KeyboardTab, listOf(2, 4, 8), tools.tabSize, { "$it" }, "Spaces for each step of indentation") { tabSize.set(it) }
                    switch("Word wrap", "Wrap long lines to fit the screen", Icons.AutoMirrored.Rounded.WrapText, tools.wordWrap) { wordWrap.set(it) }
                },
            ),
        ),
        SettingPage(
            "compiler", "Compiler", "Warnings, output and speed", Icons.Rounded.Build, -40f,
            groups = listOf(
                group {
                    choice("Warnings", Icons.Rounded.Warning, listOf("none", "default", "more", "all"), tools.warnings, { it.replaceFirstChar(Char::uppercase) }) { warnings.set(it) }
                    switch("Verbose compile output", "Show every compiler command", Icons.AutoMirrored.Rounded.Notes, tools.verbose) { verboseCompile.set(it) }
                    row("Fast native compiler", "Runs compilers outside the proot layer, many times faster") {
                        SwitchRow(
                            "Fast native compiler", "Runs compilers outside the proot layer, many times faster. Turn off if builds fail in a way they didn't before.",
                            Icons.Rounded.Bolt, tools.fastCompile, onChange = act.fastCompile,
                        )
                    }
                },
            ),
        ),
        SettingPage(
            "boards", "Board packages", "Where the Boards Manager looks for cores", Icons.Rounded.DeveloperBoard, -90f,
            groups = listOf(
                group {
                    row("Additional boards manager URLs", "index esp32 rp2040 stm32 addresses packages") { BoardUrlsRow(tools.boardUrls, tools.idle, act.saveBoardUrls) }
                },
            ),
        ),
        SettingPage(
            "linux", "Linux environment", "Repair it, or run commands in it", Icons.Rounded.Terminal, 160f,
            groups = listOf(
                group("Repair") {
                    action("Repair installed cores", "Unpacks the compilers again where files are broken", Icons.Rounded.Handyman, tools.idle, act.repairCores)
                    action("Repair or reinstall the environment", "Runs setup again. Your sketches, cores and libraries stay.", Icons.Rounded.RestartAlt, tools.idle, act.reinstall)
                    row("Disable proot seccomp acceleration", "Slower, but works around crashes on some devices") {
                        SwitchRow("Disable proot seccomp acceleration", "Slower, but works around crashes on some devices", Icons.Rounded.BugReport, tools.disableSeccomp, onChange = act.disableSeccomp)
                    }
                },
                group("Advanced") { row("Linux shell", "run command apt arduino-cli python3 root terminal", act.shell) },
            ),
        ),
        SettingPage(
            "about", "About and reset", "The version and what it is made of, or start afresh", Icons.Rounded.Info, 20f,
            groups = listOf(
                group {
                    row("Anduino ${BuildConfig.VERSION_NAME}", "version about licenses $MADE_OF") { RowFrame("Anduino ${BuildConfig.VERSION_NAME}", MADE_OF, Icons.Rounded.Info) }
                    action("Reset settings", "Everything in Settings back to its default. $STAYS", Icons.Rounded.SettingsBackupRestore, onClick = act.reset)
                },
            ),
        ),
    )
}

internal const val STAYS = "Your sketches, board, board packages and libraries stay."
private const val MADE_OF = "Builds with arduino-cli (GPL-3.0) inside an Ubuntu rootfs run by proot (GPL-2.0, from Termux). " +
    "Editor: sora-editor (LGPL-2.1). USB: usb-serial-for-android (MIT). ESP32 uploads: Espressif's flasher stubs (Apache-2.0 or MIT)."
