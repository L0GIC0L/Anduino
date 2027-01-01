package com.l0gic0l.anduino.ui

import android.app.Application
import android.content.Intent
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.core.content.FileProvider
import androidx.core.view.children
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.l0gic0l.anduino.AppContainer
import com.l0gic0l.anduino.core.ConsoleKind
import com.l0gic0l.anduino.core.Prefs
import com.l0gic0l.anduino.data.AccentColor
import com.l0gic0l.anduino.data.Corners
import com.l0gic0l.anduino.data.PaletteStyle
import com.l0gic0l.anduino.data.ThemeMode
import com.l0gic0l.anduino.data.UiPrefs
import com.l0gic0l.anduino.serial.CrashWatcherTest
import com.l0gic0l.anduino.ui.adaptive.Fold
import io.github.rosemoe.sora.widget.CodeEditor
import io.github.rosemoe.sora.widget.component.EditorAutoCompletion
import io.github.rosemoe.sora.widget.component.EditorCompletionAdapter
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The app on made-up sketches. With -Proborazzi.test.record=true it leaves pictures in src/test/screenshots. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w411dp-h891dp-xhdpi")
class AppTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var c: AppContainer

    /** What stands in for proot runs: arduino-cli that knows nothing. */
    private var cli = "#!/bin/sh\necho '{}'\n"

    private fun container(): AppContainer {
        val app = compose.activity.application
        // Where Android would have unpacked proot.
        app.applicationInfo.nativeLibraryDir = app.filesDir.path
        // Without it an error message comes up at any time and covers what a test taps.
        app.filesDir.resolve("linux").mkdirs()
        // Written by a process of its own: a file this one has open to write goes along to whatever another
        // thread starts at that moment, and until that ends Linux won't run it ("Text file busy").
        val proot = app.filesDir.resolve("libproot.so")
        ProcessBuilder("sh", "-c", "cat > \"$0\" && chmod 755 \"$0\"", proot.path).start().run {
            outputStream.use { it.write(cli.toByteArray()) }
            assertEquals(0, waitFor())
        }
        return AppContainer(app)
    }

    private fun open(prefs: UiPrefs = LIGHT, fold: Fold = Fold()) {
        c = container()
        writeSample(c)
        c.prefs.changeLook { prefs }
        compose.setContent { AnduinoContent(c, fold) }
        until { compose.onAllNodesWithText("SmartDial.ino").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun until(done: () -> Boolean) {
        compose.waitUntil(20_000) { shadowOf(Looper.getMainLooper()).idle(); done() }
        compose.waitForIdle()
    }

    private fun tap(text: String) {
        compose.onAllNodesWithText(text).onFirst().performClick()
        compose.waitForIdle()
    }

    private fun picture(name: String) = captureScreenRoboImage("src/test/screenshots/$name.png")

    private fun tour(name: String, prefs: UiPrefs) {
        open(prefs)
        picture("$name-code")
        tap("Sketches")
        until { compose.onAllNodesWithText("Blink").fetchSemanticsNodes().isNotEmpty() }
        picture("$name-sketches")
        tap("Serial")
        receiveReadings(c.monitor)
        until { compose.onAllNodesWithText("temp:", substring = true).fetchSemanticsNodes().isNotEmpty() }
        picture("$name-serial")
        tap("Settings")
        picture("$name-settings")
        tap("Look")
        picture("$name-look")
    }

    /** The screens that get something from arduino-cli, and a build under way. */
    private fun workshop(name: String, prefs: UiPrefs = LIGHT) {
        cli = SAMPLE_CLI
        open(prefs)
        picture("$name-code")
        c.console.add("arduino-cli compile -b esp32:esp32:esp32 SmartDial", ConsoleKind.COMMAND)
        c.console.info("Compiling sketch...")
        c.jobs.launch("Verifying SmartDial") { step("Compiling libraries", 0.42f); awaitCancellation() }
        until { compose.onAllNodesWithText("Compiling libraries").fetchSemanticsNodes().isNotEmpty() }
        picture("$name-building")
        c.jobs.cancel()
        until { c.jobs.current.value == null }
        tap("Sketches")
        until { compose.onAllNodesWithText("Blink").fetchSemanticsNodes().isNotEmpty() }
        picture("$name-sketches")
        tap("Examples")
        until { compose.onAllNodesWithText("Adafruit NeoPixel").fetchSemanticsNodes().isNotEmpty() }
        tap("Adafruit NeoPixel")
        picture("$name-examples")
        tap("Serial")
        receiveReadings(c.monitor)
        until { compose.onAllNodesWithText("temp:", substring = true).fetchSemanticsNodes().isNotEmpty() }
        picture("$name-serial")
        if (compose.onAllNodesWithText("Plotter").fetchSemanticsNodes().isNotEmpty()) {
            tap("Plotter")
            picture("$name-plotter")
        }
        tap("Manager")
        until { compose.onAllNodesWithText("Arduino AVR Boards").fetchSemanticsNodes().isNotEmpty() }
        picture("$name-boards")
        tap("Libraries")
        until { compose.onAllNodesWithText("Adafruit NeoPixel").fetchSemanticsNodes().isNotEmpty() }
        picture("$name-libraries")
    }

    @Test
    @Config(qualifiers = "w411dp-h797dp-xhdpi")
    fun theFoldedWorkshop() = workshop("folded")

    @Test
    @Config(qualifiers = "w411dp-h797dp-xhdpi")
    fun theFoldedWorkshopInTheDark() = workshop("folded-dark", LIGHT.copy(theme = ThemeMode.DARK))

    /** Every screen is there at once with Reduce motion on. */
    @Test fun theWorkshopWithoutMotion() = workshop("still", LIGHT.copy(reduceMotion = true))

    @Test
    @Config(qualifiers = "w841dp-h701dp-xhdpi")
    fun theUnfoldedWorkshop() = workshop("unfolded")

    @Test
    @Config(qualifiers = "w701dp-h841dp-xhdpi")
    fun theUnfoldedWorkshopUpright() = workshop("upright")

    @Test fun light() = tour("light", LIGHT)

    @Test fun dark() = tour("dark", LIGHT.copy(theme = ThemeMode.DARK))

    @Test fun another() = tour("another", LIGHT.copy(theme = ThemeMode.DARK, pureBlack = true, accent = AccentColor.RED, palette = PaletteStyle.PLAYFUL, corners = Corners.SHARP))

    @Test
    fun aFailedBuildLeadsToTheLine() {
        cli = SAMPLE_CLI
        open()
        compose.onNodeWithContentDescription("Verify").performClick()
        until { c.jobs.current.value == null && c.build.problems.value.isNotEmpty() }
        compose.onNodeWithText("SmartDial.ino, line 7 · 1 of 2").assertIsDisplayed()
        compose.onNodeWithContentDescription("Next error").performClick()
        compose.onNodeWithText("SmartDial.ino, line 13 · 2 of 2").assertIsDisplayed()
        val editor = editor()
        until { editor.cursor.leftLine == 12 }
        assertEquals(12, editor.cursor.leftColumn)
        until { editor.diagnostics?.regions?.size == 2 }
        picture("light-problems")
        compose.onNodeWithContentDescription("Dismiss errors").performClick()
        until { editor.diagnostics == null }
    }

    @Test
    fun theListOfFunctionsLeadsToThem() {
        open()
        compose.onNodeWithContentDescription("Functions").performClick()
        until { compose.onAllNodesWithText("loop()").fetchSemanticsNodes().isNotEmpty() }
        picture("light-functions")
        tap("loop()")
        val editor = editor()
        until { editor.cursor.leftLine == 10 }
        until { compose.onAllNodesWithText("loop()").fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun aSearchInAllFilesLeadsToTheOtherFile() {
        open()
        File(c.sketches.sketchbook, "SmartDial/config.h").writeText("#pragma once\n#define PIN LED\n")
        compose.onNodeWithContentDescription("Find").performClick()
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).performTextInput("led")
        tap("All files")
        until { compose.onAllNodesWithText("5 times in 2 files").fetchSemanticsNodes().isNotEmpty() }
        picture("light-search")
        compose.onNode(hasScrollToNodeAction() and hasAnyDescendant(hasText("SmartDial.ino, line 4"))).performScrollToNode(hasText("config.h, line 2"))
        tap("config.h, line 2")
        val editor = editor()
        until { editor.text.toString().startsWith("#pragma") && editor.cursor.leftLine == 1 }
        assertEquals(12, editor.cursor.leftColumn)
        until { editor.searcher.hasQuery() && editor.searcher.matchedPositionCount == 1 }
    }

    @Test
    fun theEditorKnowsTheLibraries() {
        open()
        File(c.sketches.sketchbook, "libraries/Glass/src").mkdirs()
        File(c.sketches.sketchbook, "libraries/Glass/src/Glass.h").writeText(
            "class Glass {\n public:\n  bool begin(uint8_t address = 0x3C);\n  void drawText(int x, int y, const char *text);\n  void drawText(int x, int y, int n);\n  void drawPixel(int x, int y);\n};\n",
        )
        val editor = editor()
        fun type(text: String) = compose.runOnUiThread { editor.setSelection(editor.text.lineCount - 1, 0); editor.commitText(text) }
        val completion = editor.getComponent(EditorAutoCompletion::class.java)
        val adapter = EditorAutoCompletion::class.java.getDeclaredField("adapter").apply { isAccessible = true }.get(completion) as EditorCompletionAdapter
        // The list opens a moment after it is found, on the clock of the main thread.
        fun pass() = shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
        fun offered(): List<String> = if (completion.isShowing) List(adapter.count) { i -> adapter.getItem(i).let { "${it.label}: ${it.desc}" } } else emptyList()
        type("#include <Gla")
        until { pass(); offered() == listOf("Glass.h: ") }
        compose.runOnUiThread { completion.select(0) }
        assertTrue(editor.text.toString().endsWith("#include <Glass.h"))
        compose.runOnUiThread { editor.commitText(">\n    Glass oled;\nvoid show() {\n") }
        // The editor takes two changes at once for pasting, and offers nothing then.
        compose.runOnUiThread { pass() }
        type("oled.dr")
        until { pass(); offered().toSet() == setOf("drawText: void (int x, int y, const char *text)  +1", "drawPixel: void (int x, int y)") }
        picture("light-completion")

        compose.onNodeWithContentDescription("More").performClick()
        compose.waitForIdle()
        tap("Fix indentation")
        assertTrue(editor.text.toString(), editor.text.toString().endsWith("#include <Glass.h>\nGlass oled;\nvoid show() {\n  oled.dr"))
        compose.runOnUiThread { editor.undo() }
        assertTrue(editor.text.toString(), editor.text.toString().endsWith("    Glass oled;\nvoid show() {\noled.dr"))
    }

    @Test
    fun aSketchIsSharedWithoutItsSecrets() {
        open()
        File(c.sketches.sketchbook, "Blink/arduino_secrets.h").writeText("#define PASS \"x\"")
        tap("Sketches")
        until { compose.onAllNodesWithText("Blink").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Share Blink").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Leave out arduino_secrets.h?").assertIsDisplayed()
        picture("light-secrets")
        // FileProvider keeps its folders for as long as a process lives, and each test has folders of its own.
        FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.let { (it.get(null) as MutableMap<*, *>).clear() }
        tap("Leave out")
        val activity = shadowOf(compose.activity)
        var chooser: Intent? = null
        until { chooser = chooser ?: activity.nextStartedActivity; chooser != null }
        val zip = File(compose.activity.cacheDir, "export/Blink.zip")
        val names = java.util.zip.ZipFile(zip).use { it.entries().toList().map { e -> e.name } }
        assertEquals(listOf("Blink/Blink.ino", "Blink/config.h"), names)
        compose.onNodeWithContentDescription("More options").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Back up all sketches").assertIsDisplayed()
        picture("light-sketch-menu")
    }

    private fun editor(): CodeEditor {
        fun find(view: View): CodeEditor? = view as? CodeEditor ?: (view as? ViewGroup)?.children?.firstNotNullOfOrNull(::find)
        return find(compose.activity.window.decorView)!!
    }

    @Test
    fun setupShowsUntilTheEnvironmentIsThere() {
        c = container()
        c.envReady.value = false
        compose.setContent { AnduinoContent(c, Fold()) }
        compose.onNodeWithText("Welcome to Anduino").assertIsDisplayed()
        picture("light-setup")
    }

    @Test
    fun settingsChangeTheLookAndAreKept() {
        open()
        tap("Settings")
        tap("Look")
        compose.onNodeWithText("Dark").performScrollTo().performClick()
        compose.onNodeWithText("Sharp").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(LIGHT.copy(theme = ThemeMode.DARK, corners = Corners.SHARP), c.prefs.look.value)
        // As after the app was closed.
        assertEquals(c.prefs.look.value, Prefs(compose.activity.application).look.value)
    }

    @Test
    fun accentsWaitForDynamicColorToGoOff() {
        open(UiPrefs(theme = ThemeMode.LIGHT))
        tap("Settings")
        tap("Look")
        compose.onNodeWithContentDescription("Rose").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Dynamic color").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Rose").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(AccentColor.ROSE, c.prefs.look.value.accent)
    }

    @Test
    fun theSearchFindsASettingAndChangesIt() {
        open()
        tap("Settings")
        tap("Search settings")
        compose.onNode(hasSetTextAction()).performTextInput("word wr")
        compose.onNodeWithText("Word wrap").performClick()
        compose.waitForIdle()
        assertTrue(c.prefs.wordWrap.value)
        picture("light-search")
    }

    @Test
    fun resetAsksFirstAndKeepsTheBoardAndItsPackages() {
        open()
        c.prefs.tabSize.set(8)
        c.prefs.disableSeccomp.set(true)
        c.env.disableSeccomp = true
        c.prefs.boardManagerUrls.set("https://example.com/index.json")
        tap("Settings")
        tap("About and reset")
        tap("Reset settings")
        assertEquals(8, c.prefs.tabSize.value)
        compose.onNodeWithText("Reset").performClick()
        compose.waitForIdle()
        assertEquals(UiPrefs(), c.prefs.look.value)
        assertEquals(2, c.prefs.tabSize.value)
        assertFalse(c.env.disableSeccomp)
        assertEquals("ESP32 Dev Module", c.prefs.boardName.value)
        assertEquals("https://example.com/index.json", c.prefs.boardManagerUrls.value)
    }

    @Test
    fun aBoardPackageIsAddedToTheAddresses() {
        open()
        c.prefs.boardManagerUrls.set("")
        tap("Settings")
        tap("Board packages")
        compose.onAllNodesWithText("+ ", substring = true).onFirst().performClick()
        compose.onNodeWithText("Save and update index").assertIsDisplayed()
        picture("light-boards")
    }

    @Test
    fun backAndTheTabBothReturnToTheListOfSettings() {
        open()
        tap("Settings")
        tap("Motion")
        picture("light-motion")
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        compose.onNodeWithText("Search settings").assertIsDisplayed()
        tap("Editor")
        compose.onNodeWithText("Tab size").assertIsDisplayed()
        compose.onAllNodesWithText("Settings").onLast().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Search settings").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w841dp-h701dp-xhdpi")
    fun theMonitorAndThePlotterKeepClearOfTheHinge() {
        // 841 dp at two pixels each, with a hinge of 20 pixels.
        val hinge = Rect(831f, 0f, 851f, 1402f)
        open(fold = Fold(book = true, hinge = hinge))
        tap("Serial")
        receiveReadings(c.monitor)
        until { compose.onAllNodesWithText("temp:", substring = true).fetchSemanticsNodes().isNotEmpty() }
        val left = compose.onNodeWithText("Not connected").fetchSemanticsNode().boundsInWindow
        val right = compose.onNodeWithText("500 points").fetchSemanticsNode().boundsInWindow
        assertTrue("$left", left.right <= hinge.left)
        assertTrue("$right", right.left >= hinge.right)
        picture("book-serial")
    }

    @Test
    @Config(qualifiers = "w701dp-h841dp-xhdpi")
    fun settingsKeepClearOfAHingeAcross() {
        val hinge = Rect(0f, 831f, 1402f, 851f)
        open(fold = Fold(tabletop = true, hinge = hinge))
        tap("Settings")
        tap("Look")
        val rows = compose.onAllNodes(hasScrollAction()).fetchSemanticsNodes().maxOf { it.boundsInWindow.top }
        assertTrue("$rows", rows >= hinge.bottom)
        picture("tabletop-look")
    }

    private companion object {
        val LIGHT = UiPrefs(theme = ThemeMode.LIGHT, dynamicColor = false)
    }

    @Test
    fun theMonitorIsFilteredAndSaved() {
        open()
        tap("Serial")
        receiveReadings(c.monitor)
        until { compose.onAllNodesWithText("temp:", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("More").performClick()
        compose.waitForIdle()
        picture("serial-menu")
        tap("Filter lines")
        compose.onNodeWithText("Show lines with…").performTextInput("TEMP:22.0")
        compose.waitForIdle()
        val count = c.monitor.lines.value.count { "temp:22.0" in it.text }
        assertTrue("$count", count in 1..119)
        compose.onNodeWithText("$count of 120").assertIsDisplayed()
        picture("serial-filter")
        compose.onNodeWithContentDescription("Close the filter").performClick()
        compose.waitForIdle()

        compose.onNodeWithContentDescription("More").performClick()
        compose.waitForIdle()
        tap("Share plot data (CSV)")
        val export = compose.activity.cacheDir.resolve("export")
        until { export.listFiles().orEmpty().any { it.extension == "csv" && it.length() > 0 } }
        val csv = export.listFiles()!!.first { it.extension == "csv" }.readLines()
        assertEquals("ms,temp,hum", csv[0])
        assertEquals(121, csv.size)
    }

    @Test
    fun aCrashLeadsToItsLine() {
        open()
        c.prefs.fqbn.set("esp32:esp32:esp32")
        val sketch = "${c.env.rootPath}/root/Arduino/SmartDial"
        val build = c.env.hostPath(c.cli.buildPathFor("SmartDial", "esp32:esp32:esp32")).apply { mkdirs() }
        build.resolve("SmartDial.ino.elf").writeText("firmware")
        val bin = c.env.hostPath("/root/tools/bin").apply { mkdirs() }
        bin.resolve("xtensa-esp32-elf-addr2line").writeText("")
        // Answers in place of proot, for what is run in the Linux environment.
        compose.activity.filesDir.resolve("libproot.so").writeText(
            """
            |#!/bin/sh
            |case "$*" in
            |*addr2line*) cat <<'EOF'
            |0x400d15f1: readKnob(int*) at $sketch/SmartDial.ino:12
            |0x400d1625: loop() at $sketch/SmartDial.ino:14
            |0x400d2f7d: loopTask(void*) at /root/.arduino15/packages/esp32/hardware/esp32/3.0.7/cores/esp32/main.cpp:74
            |0x40088b9d: vPortTaskWrapper at /IDF/components/freertos/port.c:162
            |EOF
            |;;
            |*show-properties*) echo "compiler.path=/root/tools/bin/"; echo "compiler.cpp.cmd=xtensa-esp32-elf-g++";;
            |esac
            """.trimMargin().replace("\"$*\"", "\"\$*\""),
        )
        tap("Serial")
        receive(c.monitor, CrashWatcherTest.ESP32.trimIndent() + "\n")
        until { compose.onAllNodesWithText("Find the line").fetchSemanticsNodes().isNotEmpty() }
        picture("serial-crash")
        tap("Find the line")
        until { compose.onAllNodesWithText("readKnob(int*)").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("The board does not run the last build", substring = true).assertIsDisplayed()
        picture("serial-crash-lines")
        tap("loop()")
        until { compose.onAllNodesWithText("SmartDial.ino").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("readKnob(int*)").assertDoesNotExist()
    }
}
