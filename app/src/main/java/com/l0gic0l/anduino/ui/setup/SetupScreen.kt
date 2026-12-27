package com.l0gic0l.anduino.ui.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.l0gic0l.anduino.AppContainer
import com.l0gic0l.anduino.ui.code.ConsolePane
import com.l0gic0l.anduino.ui.common.JobProgress
import com.l0gic0l.anduino.ui.expressive.Badge
import com.l0gic0l.anduino.ui.expressive.ShapeBadge
import com.l0gic0l.anduino.ui.expressive.StackRow
import com.l0gic0l.anduino.ui.expressive.TitledCard
import com.l0gic0l.anduino.ui.theme.corner

/** First run: installs the Linux environment, arduino-cli and (optionally) the ESP32 core. */
@Composable
fun SetupScreen(c: AppContainer) {
    val job by c.jobs.current.collectAsStateWithLifecycle()
    val log by c.console.entries.collectAsStateWithLifecycle()
    var withEsp32 by rememberSaveable { mutableStateOf(true) }
    var withAvr by rememberSaveable { mutableStateOf(false) }

    Surface(Modifier.fillMaxSize()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.safeDrawingPadding().fillMaxSize().padding(16.dp),
        ) {
            Column(
                Modifier.widthIn(max = 640.dp).weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ShapeBadge(Icons.Default.Memory, Badge.PUFFY, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary, size = 80.dp, active = job != null)
                Text("Welcome to Anduino", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                Text(
                    "Anduino compiles with arduino-cli, the same engine Arduino IDE 2 uses, running in a small " +
                        "Ubuntu environment inside the app (no root needed). Every Arduino board package and " +
                        "library works the way it does on a desktop.",
                    style = MaterialTheme.typography.bodyLarge,
                )
                TitledCard(Icons.Default.Download, "Setup downloads") {
                    Download("Ubuntu 24.04 base + python3", "about 60 MB")
                    Download("arduino-cli", "about 20 MB")
                    Download("ESP32 core with all toolchains", "about 1.5 GB once installed")
                    Text(
                        "Wi-Fi recommended. Keep the app open or let it run in the background; a notification shows progress.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Core(0, "ESP32 core", "esp32 by Espressif", withEsp32, job == null) { withEsp32 = it }
                    Core(1, "Arduino AVR boards", "Uno, Nano, Mega", withAvr, job == null) { withAvr = it }
                }
                job?.let { j ->
                    Text(j.step ?: j.title, style = MaterialTheme.typography.titleSmall)
                    JobProgress(j.progress)
                }
                if (log.isNotEmpty()) {
                    Surface(Modifier.fillMaxWidth().height(260.dp), shape = corner(24.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                        ConsolePane(log, Modifier.padding(vertical = 8.dp))
                    }
                }
            }
            Row(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(top = 12.dp)) {
                if (job != null) {
                    OutlinedButton(onClick = c.jobs::cancel, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("Cancel") }
                } else {
                    Button(onClick = { startSetup(c, withEsp32, withAvr) }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                        Text(if (log.isEmpty()) "Install" else "Retry")
                    }
                }
            }
        }
    }
}

@Composable
private fun Download(what: String, size: String) = Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
    Text(what, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    Text(size, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
}

/** A core that setup can install as well. */
@Composable
private fun Core(index: Int, name: String, detail: String, on: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) = StackRow(
    index, 2, title = { Text(name) }, subtitle = { Text(detail) },
    leading = { ShapeBadge(Icons.Default.DeveloperBoard, Badge.COOKIE, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer, size = 42.dp, active = on) },
    trailing = { Switch(checked = on, onCheckedChange = null, enabled = enabled) },
    // One thing to touch and for TalkBack to read, not a row with a switch in it.
    touch = Modifier.toggleable(on, enabled = enabled, role = Role.Switch, onValueChange = onChange),
)

private fun startSetup(c: AppContainer, withEsp32: Boolean, withAvr: Boolean) {
    c.jobs.launch("Setting up") {
        c.env.disableSeccomp = c.prefs.disableSeccomp.value
        c.bootstrapper.install(c.dnsServers(), c.prefs.boardUrlList()) { step, fraction, line ->
            step(step, fraction)
            line?.let(c.console::append)
        }
        val log: (com.l0gic0l.anduino.env.OutputLine) -> Unit = { line ->
            c.console.append(line)
            if (line.transient) step(line.text)
        }
        if (withEsp32) {
            step("Installing ESP32 core (this takes a while)")
            if (c.cli.coreInstall("esp32:esp32", null, log) != 0) {
                c.console.error("ESP32 core install failed; retry from the Boards Manager.")
            } else if (c.prefs.fqbn.value == null) {
                c.prefs.fqbn.set("esp32:esp32:esp32")
                c.prefs.boardName.set("ESP32 Dev Module")
            }
        }
        if (withAvr) {
            step("Installing Arduino AVR core")
            if (c.cli.coreInstall("arduino:avr", null, log) != 0) {
                c.console.error("AVR core install failed; retry from the Boards Manager.")
            } else if (c.prefs.fqbn.value == null) {
                c.prefs.fqbn.set("arduino:avr:uno")
                c.prefs.boardName.set("Arduino Uno")
            }
        }
        if (withEsp32 || withAvr) c.repair.verifyAfterInstall(this)
        c.console.success("Setup complete.")
        c.envReady.value = true
    }
}
