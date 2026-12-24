package com.l0gic0l.anduino.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.l0gic0l.anduino.AppContainer
import com.l0gic0l.anduino.env.Bootstrapper
import com.l0gic0l.anduino.env.OutputLine
import com.l0gic0l.anduino.ui.code.ConsolePane
import com.l0gic0l.anduino.ui.theme.MonoFamily

/** Anduino's own settings on the settings screen, with the dialogs they open. [page] is the id of the page on show, if any. */
@Composable
fun AnduinoSettings(c: AppContainer, page: String?, onOpen: (String?) -> Unit) {
    val p = c.prefs
    val look by p.look.collectAsStateWithLifecycle()
    val fontSize by p.editorFontSize.flow.collectAsStateWithLifecycle()
    val tabSize by p.tabSize.flow.collectAsStateWithLifecycle()
    val wordWrap by p.wordWrap.flow.collectAsStateWithLifecycle()
    val warnings by p.warnings.flow.collectAsStateWithLifecycle()
    val verbose by p.verboseCompile.flow.collectAsStateWithLifecycle()
    val urls by p.boardManagerUrls.flow.collectAsStateWithLifecycle()
    val fast by p.fastCompile.flow.collectAsStateWithLifecycle()
    val noSeccomp by p.disableSeccomp.flow.collectAsStateWithLifecycle()
    val job by c.jobs.current.collectAsStateWithLifecycle()
    var confirmReinstall by rememberSaveable { mutableStateOf(false) }
    var confirmReset by rememberSaveable { mutableStateOf(false) }

    val tools = ToolSettings(fontSize, tabSize, wordWrap, warnings, verbose, urls, fast, noSeccomp, idle = job == null)
    val actions = SettingsActions(
        prefs = p,
        saveBoardUrls = { draft ->
            p.boardManagerUrls.set(draft)
            c.jobs.launch("Updating board index") {
                c.cli.setBoardManagerUrls(p.boardUrlList())
                c.cli.updateIndexes { line -> c.console.append(line); if (line.transient) step(line.text) }
                c.console.success("Board index updated. Install new cores from the Boards Manager.")
            }
        },
        fastCompile = {
            p.fastCompile.set(it)
            if (!it) c.fastBuild.removeOverrides()
        },
        disableSeccomp = {
            p.disableSeccomp.set(it)
            c.env.disableSeccomp = it
        },
        repairCores = { c.jobs.launch("Repairing toolchains") { c.repair.repair(this) } },
        reinstall = { confirmReinstall = true },
        reset = { confirmReset = true },
        shell = { ShellRow(c) },
    )
    SettingsScreen(settingsPages(look, tools, actions), page, onOpen)

    if (confirmReset) {
        ResetDialog(
            onReset = {
                p.resetSettings()
                c.env.disableSeccomp = p.disableSeccomp.value
            },
            onDismiss = { confirmReset = false },
        )
    }
    if (confirmReinstall) {
        AlertDialog(
            onDismissRequest = { confirmReinstall = false },
            title = { Text("Reinstall the environment?") },
            text = {
                Text(
                    "Setup runs again: Ubuntu packages and arduino-cli are refreshed. Your sketches, " +
                        "installed cores and libraries are kept.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmReinstall = false
                    c.env.clearInstalledMarker()
                    c.envReady.value = false
                }) { Text("Reinstall") }
            },
            dismissButton = { TextButton(onClick = { confirmReinstall = false }) { Text("Cancel") } },
        )
    }
}

@Composable
internal fun TextSizeRow(size: Float, onChange: (Float) -> Unit) {
    Column {
        RowFrame("Font size", "${size.toInt()} sp", Icons.Rounded.FormatSize)
        Slider(
            value = size,
            onValueChange = onChange,
            valueRange = 10f..24f,
            steps = 13,
            modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 14.dp).semantics { contentDescription = "Font size" },
        )
    }
}

/** The addresses of further board packages. They are saved when their index is fetched. */
@Composable
internal fun BoardUrlsRow(urls: String, idle: Boolean, onSave: (String) -> Unit) {
    var draft by rememberSaveable(urls) { mutableStateOf(urls) }
    Column {
        RowFrame("Additional boards manager URLs", "One on each line", Icons.Rounded.Link)
        Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                minLines = 3,
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFamily),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Boards manager URLs" },
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Bootstrapper.PRESET_URLS.forEach { (name, url) ->
                    if (!draft.contains(url)) AssistChip(onClick = { draft = (draft.trimEnd() + "\n" + url).trim() }, label = { Text("+ $name") })
                }
            }
            FilledTonalButton(onClick = { onSave(draft.trim()) }, enabled = idle) { Text("Save and update index") }
        }
    }
}

/** Runs a shell command inside the Ubuntu environment; output goes to the Output log. */
@Composable
private fun ShellRow(c: AppContainer) {
    var command by rememberSaveable { mutableStateOf("arduino-cli version") }
    val job by c.jobs.current.collectAsStateWithLifecycle()
    val log by c.console.entries.collectAsStateWithLifecycle()
    var open by rememberSaveable { mutableStateOf(false) }
    val run = {
        open = true
        c.jobs.launch("Shell") {
            c.console.append(OutputLine("$ $command", false))
            val code = c.env.stream(listOf("/bin/bash", "-lc", command)) { c.console.append(it) }
            c.console.info("exit code $code")
        }
        Unit
    }
    Column {
        RowFrame("Linux shell", "Run any command (apt, arduino-cli, python3…) as root inside the environment", Icons.Rounded.Terminal)
        Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = command,
                onValueChange = { command = it },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFamily),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { run() }),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Command" },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = run, enabled = job == null && command.isNotBlank()) { Text("Run") }
                if (job != null) OutlinedButton(onClick = c.jobs::cancel) { Text("Stop") }
                TextButton(onClick = { open = !open }) { Text(if (open) "Hide output" else "Show output") }
            }
            if (open) Card(Modifier.fillMaxWidth().height(240.dp)) { ConsolePane(log) }
        }
    }
}
