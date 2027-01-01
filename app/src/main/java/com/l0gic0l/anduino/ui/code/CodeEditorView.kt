package com.l0gic0l.anduino.ui.code

import android.content.Context
import android.graphics.Typeface
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import com.l0gic0l.anduino.core.Completion
import com.l0gic0l.anduino.core.Problem
import com.l0gic0l.anduino.core.indented
import io.github.rosemoe.sora.event.ContentChangeEvent
import io.github.rosemoe.sora.lang.diagnostic.DiagnosticDetail
import io.github.rosemoe.sora.lang.diagnostic.DiagnosticProvider
import io.github.rosemoe.sora.lang.diagnostic.DiagnosticRegion
import io.github.rosemoe.sora.lang.diagnostic.DiagnosticsContainer
import io.github.rosemoe.sora.langs.textmate.TextMateColorScheme
import io.github.rosemoe.sora.langs.textmate.TextMateLanguage
import io.github.rosemoe.sora.langs.textmate.registry.FileProviderRegistry
import io.github.rosemoe.sora.langs.textmate.registry.GrammarRegistry
import io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry
import io.github.rosemoe.sora.langs.textmate.registry.model.ThemeModel
import io.github.rosemoe.sora.langs.textmate.registry.provider.AssetsFileResolver
import io.github.rosemoe.sora.text.Content
import io.github.rosemoe.sora.widget.CodeEditor
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme
import io.github.rosemoe.sora.widget.subscribeAlways
import kotlinx.coroutines.awaitCancellation
import org.eclipse.tm4e.core.registry.IThemeSource

/** One-time TextMate registry setup (grammars and the two VS Code themes from assets). */
object EditorSetup {
    private var initialized = false

    @Synchronized
    fun ensureInitialized(context: Context) {
        if (initialized) return
        val files = FileProviderRegistry.getInstance()
        files.addFileProvider(AssetsFileResolver(context.applicationContext.assets))
        val themes = ThemeRegistry.getInstance()
        for ((name, dark) in listOf("dark-plus" to true, "light-plus" to false)) {
            val path = "textmate/$name.json"
            val model = ThemeModel(IThemeSource.fromInputStream(files.tryGetInputStream(path), path, null), name)
            model.isDark = dark
            themes.loadTheme(model, false)
        }
        // A current theme must exist before a TextMateLanguage is created; applyColors() picks the right one.
        themes.setTheme("light-plus")
        GrammarRegistry.getInstance().loadGrammars("textmate/languages.json")
        initialized = true
    }

    fun newLanguage(suggest: (String) -> Completion): TextMateLanguage =
        SketchLanguage(suggest).apply {
            setCompleterKeywords(ARDUINO_KEYWORDS)
            tabSize = 2
        }

    /** VS Code token colours, Material You chrome. */
    fun applyColors(editor: CodeEditor, dark: Boolean, c: ColorScheme) {
        // Every color used below: the accent, the palette and the contrast may each change some of them alone.
        val key = listOf(
            dark, c.surface, c.onSurface, c.onSurfaceVariant, c.primary, c.outline, c.outlineVariant,
            c.tertiaryContainer, c.secondaryContainer, c.surfaceContainerHigh, c.error, c.tertiary,
        )
        val last = editor.tag as? List<*>
        if (last == key) return
        editor.tag = key
        if (last?.first() != dark) ThemeRegistry.getInstance().setTheme(if (dark) "dark-plus" else "light-plus")
        val scheme = (editor.colorScheme as? TextMateColorScheme)
            ?: TextMateColorScheme.create(ThemeRegistry.getInstance()).also { editor.colorScheme = it }
        fun set(id: Int, color: androidx.compose.ui.graphics.Color) = scheme.setColor(id, color.toArgb())
        set(EditorColorScheme.WHOLE_BACKGROUND, c.surface)
        set(EditorColorScheme.LINE_NUMBER_BACKGROUND, c.surface)
        set(EditorColorScheme.LINE_NUMBER, c.onSurfaceVariant.copy(alpha = 0.55f))
        set(EditorColorScheme.LINE_NUMBER_CURRENT, c.primary)
        set(EditorColorScheme.LINE_DIVIDER, c.outlineVariant.copy(alpha = 0.4f))
        set(EditorColorScheme.CURRENT_LINE, c.onSurface.copy(alpha = 0.05f))
        set(EditorColorScheme.SELECTION_INSERT, c.primary)
        set(EditorColorScheme.SELECTION_HANDLE, c.primary)
        set(EditorColorScheme.SELECTED_TEXT_BACKGROUND, c.primary.copy(alpha = 0.28f))
        set(EditorColorScheme.MATCHED_TEXT_BACKGROUND, c.tertiaryContainer)
        set(EditorColorScheme.BLOCK_LINE, c.outlineVariant.copy(alpha = 0.5f))
        set(EditorColorScheme.BLOCK_LINE_CURRENT, c.outline)
        set(EditorColorScheme.SCROLL_BAR_THUMB, c.onSurface.copy(alpha = 0.25f))
        set(EditorColorScheme.SCROLL_BAR_THUMB_PRESSED, c.primary)
        set(EditorColorScheme.COMPLETION_WND_BACKGROUND, c.surfaceContainerHigh)
        set(EditorColorScheme.COMPLETION_WND_CORNER, c.outlineVariant)
        set(EditorColorScheme.COMPLETION_WND_TEXT_PRIMARY, c.onSurface)
        set(EditorColorScheme.COMPLETION_WND_TEXT_SECONDARY, c.onSurfaceVariant)
        set(EditorColorScheme.COMPLETION_WND_ITEM_CURRENT, c.secondaryContainer)
        set(EditorColorScheme.TEXT_ACTION_WINDOW_BACKGROUND, c.surfaceContainerHigh)
        set(EditorColorScheme.PROBLEM_ERROR, c.error)
        set(EditorColorScheme.PROBLEM_WARNING, c.tertiary)
        set(EditorColorScheme.DIAGNOSTIC_TOOLTIP_BACKGROUND, c.surfaceContainerHigh)
        set(EditorColorScheme.DIAGNOSTIC_TOOLTIP_BRIEF_MSG, c.onSurface)
        set(EditorColorScheme.DIAGNOSTIC_TOOLTIP_DETAILED_MSG, c.onSurfaceVariant)
        set(EditorColorScheme.TEXT_ACTION_WINDOW_ICON_COLOR, c.onSurface)
        editor.invalidate()
    }

    private val ARDUINO_KEYWORDS = arrayOf(
        // Arduino core API
        "setup", "loop", "pinMode", "digitalWrite", "digitalRead", "analogRead", "analogWrite",
        "analogReadResolution", "analogWriteResolution", "analogReference", "delay", "delayMicroseconds",
        "millis", "micros", "tone", "noTone", "pulseIn", "pulseInLong", "shiftIn", "shiftOut",
        "attachInterrupt", "detachInterrupt", "digitalPinToInterrupt", "interrupts", "noInterrupts",
        "random", "randomSeed", "map", "constrain", "min", "max", "abs", "sq", "sqrt", "pow",
        "bitRead", "bitWrite", "bitSet", "bitClear", "bit", "highByte", "lowByte",
        "HIGH", "LOW", "INPUT", "OUTPUT", "INPUT_PULLUP", "INPUT_PULLDOWN", "LED_BUILTIN",
        "CHANGE", "RISING", "FALLING", "Serial", "Serial1", "Serial2", "Wire", "SPI",
        "begin", "end", "available", "read", "write", "print", "println", "printf", "flush",
        "readString", "readStringUntil", "parseInt", "parseFloat", "setTimeout",
        "String", "byte", "word", "boolean", "uint8_t", "uint16_t", "uint32_t", "uint64_t",
        "int8_t", "int16_t", "int32_t", "int64_t", "size_t", "PROGMEM", "F",
        // ESP32
        "WiFi", "WiFiClient", "WiFiServer", "WiFiUDP", "WiFiClientSecure", "HTTPClient", "WebServer",
        "Preferences", "esp_sleep_enable_timer_wakeup", "esp_deep_sleep_start", "ESP", "ledcAttach",
        "ledcWrite", "touchRead", "xTaskCreate", "xTaskCreatePinnedToCore", "vTaskDelay", "pdMS_TO_TICKS",
        "portTICK_PERIOD_MS", "TaskHandle_t", "SemaphoreHandle_t", "QueueHandle_t",
        // C++
        "void", "int", "long", "short", "char", "float", "double", "bool", "unsigned", "signed",
        "const", "static", "volatile", "constexpr", "auto", "struct", "class", "enum", "union",
        "public", "private", "protected", "virtual", "override", "template", "typename", "namespace",
        "using", "return", "if", "else", "for", "while", "do", "switch", "case", "default", "break",
        "continue", "goto", "sizeof", "new", "delete", "nullptr", "true", "false", "this",
        "#include", "#define", "#ifdef", "#ifndef", "#endif", "#pragma",
    )
}

/** Underlines [problems], which belong to the text that [editor] shows, until this is cancelled. */
suspend fun showProblems(editor: CodeEditor, problems: List<Problem>): Nothing {
    val provider = object : DiagnosticProvider {
        override fun provideDiagnostics(container: DiagnosticsContainer) = container.addDiagnostics(problems.mapNotNull { regionOf(editor.text, it) })
    }
    try {
        editor.registerDiagnosticProvider(provider)
        awaitCancellation()
    } finally {
        editor.unregisterDiagnosticProvider(provider)
        if (!editor.isReleased) editor.invalidateDiagnostics()
    }
}

private fun regionOf(text: Content, problem: Problem): DiagnosticRegion? {
    if (problem.line !in 1..text.lineCount) return null
    val line = text.getLine(problem.line - 1)
    val from = (problem.column - 1).coerceIn(0, line.length)
    // The word at that place, or one character.
    val to = (from until line.length).firstOrNull { !line[it].isLetterOrDigit() && line[it] != '_' }?.let { maxOf(it, from + 1) } ?: line.length
    return DiagnosticRegion(
        text.getCharIndex(problem.line - 1, if (from == to) maxOf(0, from - 1) else from), text.getCharIndex(problem.line - 1, to),
        if (problem.isError) DiagnosticRegion.SEVERITY_ERROR else DiagnosticRegion.SEVERITY_WARNING, 0L, DiagnosticDetail(problem.message, null, null, null),
    )
}

/** Puts the cursor where [problem] is and scrolls there. */
fun moveTo(editor: CodeEditor, problem: Problem) {
    val line = (problem.line - 1).coerceIn(0, editor.text.lineCount - 1)
    editor.setSelection(line, (problem.column - 1).coerceIn(0, editor.text.getColumnCount(line)))
    editor.ensureSelectionVisible()
}

/** Indents all of [text] anew, as one step to undo. Only the ends of lines are touched. Returns whether anything changed. */
fun fixIndentation(text: Content, tabSize: Int): Boolean {
    val lines = List(text.lineCount) { text.getLineString(it) }
    val tidy = indented(lines.joinToString("\n"), tabSize).split('\n')
    if (tidy == lines) return false
    text.beginBatchEdit()
    try {
        for ((i, line) in lines.withIndex()) {
            val new = tidy[i]
            if (new == line) continue
            val kept = line.trim()
            val end = if (kept.isEmpty()) line.length else line.trimEnd().length
            if (end < line.length) text.delete(i, end, i, line.length)
            val from = if (kept.isEmpty()) line.length else line.length - line.trimStart().length
            text.replace(i, 0, i, minOf(from, text.getColumnCount(i)), new.takeWhile { it.isWhitespace() })
        }
    } finally {
        text.endBatchEdit()
    }
    return true
}

/**
 * The sora-editor [CodeEditor] hosted in Compose. Each file has its own [Content]
 * instance (owned by the ViewModel), which the editor swaps in without losing undo.
 */
@Composable
fun CodeEditorView(
    content: Content?,
    fontSize: Float,
    tabSize: Int,
    wordWrap: Boolean,
    dark: Boolean,
    onEdited: () -> Unit,
    /** What can follow the text up to the cursor; called on a thread of the editor. */
    suggest: (String) -> Completion,
    onEditorReady: (CodeEditor?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val latestOnEdited by rememberUpdatedState(onEdited)
    val latestSuggest by rememberUpdatedState(suggest)
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            EditorSetup.ensureInitialized(ctx)
            CodeEditor(ctx).apply {
                typefaceText = Typeface.MONOSPACE
                typefaceLineNumber = Typeface.MONOSPACE
                setEditorLanguage(EditorSetup.newLanguage { latestSuggest(it) })
                isLineNumberEnabled = true
                setPinLineNumber(true)
                setHighlightCurrentLine(true)
                isHighlightBracketPair = true
                isBlockLineEnabled = true
                props.symbolPairAutoCompletion = true
                subscribeAlways<ContentChangeEvent> { e ->
                    if (e.action != ContentChangeEvent.ACTION_SET_NEW_TEXT) latestOnEdited()
                }
                onEditorReady(this)
            }
        },
        update = { editor ->
            if (content != null && editor.text !== content) editor.setText(content, true, null)
            editor.setTextSize(fontSize)
            editor.tabWidth = tabSize
            (editor.editorLanguage as? TextMateLanguage)?.tabSize = tabSize
            if (editor.isWordwrap != wordWrap) editor.isWordwrap = wordWrap
            EditorSetup.applyColors(editor, dark, colors)
        },
        onRelease = { editor ->
            onEditorReady(null)
            editor.release()
        },
    )
}
