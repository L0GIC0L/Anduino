package com.l0gic0l.anduino.ui.serial

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.l0gic0l.anduino.AppContainer
import com.l0gic0l.anduino.core.BuildActions
import com.l0gic0l.anduino.core.CrashReport
import com.l0gic0l.anduino.serial.LineEnding
import com.l0gic0l.anduino.serial.MonitorState
import com.l0gic0l.anduino.serial.PlotSnapshot
import com.l0gic0l.anduino.serial.SerialExport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

class SerialViewModel(private val c: AppContainer) : ViewModel() {
    private val prefs = c.prefs
    val state = c.monitor.state
    val lines = c.monitor.lines
    val partial = c.monitor.partial
    val plotVersion = c.monitor.plotVersion
    val ports = c.usbPorts.ports
    val selectedPort = prefs.port.flow
    val baud = prefs.baud.flow
    val lineEnding = prefs.lineEnding.flow
    val timestamps = prefs.showTimestamps.flow
    val autoScroll = prefs.autoScroll.flow
    val plotWindow = prefs.plotterWindow.flow
    val sent = prefs.sentMessages.flow.map { it.lines().filter(String::isNotEmpty) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** What the monitor's lines must contain to be shown, or null when it shows all. */
    private val _filter = MutableStateFlow<String?>(null)
    val filter: StateFlow<String?> = _filter.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    init {
        synchronized(c.monitor.plotter) { c.monitor.plotter.capacity = prefs.plotterWindow.value }
    }

    val isConnected: Boolean get() = state.value is MonitorState.Connected

    fun plotSnapshot(): PlotSnapshot = synchronized(c.monitor.plotter) { c.monitor.plotter.snapshot() }

    fun selectPort(deviceName: String) {
        prefs.port.set(deviceName)
        if (isConnected) connect()
    }

    fun connect() {
        val chosen = prefs.port.value?.takeUnless { it.startsWith(BuildActions.OTA_PREFIX) }
        val ports = c.usbPorts.ports.value
        val port = chosen?.takeIf { p -> ports.any { it.deviceName == p } } ?: ports.singleOrNull()?.deviceName
        if (port == null) {
            _messages.tryEmit(if (ports.isEmpty()) "No USB serial device connected" else "Select a port first")
            return
        }
        prefs.port.set(port)
        viewModelScope.launch { c.monitor.connect(port, prefs.baud.value) }
    }

    fun disconnect() {
        viewModelScope.launch { c.monitor.disconnect() }
    }

    fun toggleConnection() = if (isConnected) disconnect() else connect()

    fun setBaud(baud: Int) {
        prefs.baud.set(baud)
        if (isConnected) connect()
    }

    fun send(text: String) {
        prefs.sentMessages.set(SerialExport.remember(sent.value, text).joinToString("\n"))
        viewModelScope.launch { c.monitor.send(text, prefs.lineEnding.value) }
    }

    fun setFilter(text: String?) {
        _filter.value = text
    }

    /** What the monitor received, or null with a message when that is nothing. */
    fun logText(): String? = lines.value.takeIf { it.isNotEmpty() }?.let { SerialExport.log(it, timestamps.value) }
        ?: nothing("The monitor is empty")

    fun plotCsv(): String? = plotSnapshot().takeIf { it.rows.isNotEmpty() }?.let(SerialExport::csv) ?: nothing("The plotter has no data")

    private fun nothing(message: String): String? {
        _messages.tryEmit(message)
        return null
    }

    fun write(context: Context, uri: Uri, text: String) {
        viewModelScope.launch {
            val written = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }
            }
            _messages.tryEmit(if (written.isSuccess) "Saved" else "Could not save: ${written.exceptionOrNull()?.message}")
        }
    }

    /** A file other apps can read, for sharing. */
    suspend fun shared(context: Context, name: String, text: String): Uri = withContext(Dispatchers.IO) {
        val file = File(context.cacheDir, "export").apply { mkdirs() }.resolve(name)
        file.writeText(text)
        FileProvider.getUriForFile(context, context.packageName + ".files", file)
    }

    /** The last crash that the board reported, and what was found out about it. */
    val crash = c.monitor.crash
    private val _decoding = MutableStateFlow(false)
    val decoding: StateFlow<Boolean> = _decoding.asStateFlow()
    private val _crashReport = MutableStateFlow<CrashReport?>(null)
    val crashReport: StateFlow<CrashReport?> = _crashReport.asStateFlow()

    fun dismissCrash() = c.monitor.dismissCrash()

    fun closeCrashReport() {
        _crashReport.value = null
    }

    fun copyCrash(context: Context, report: CrashReport) {
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Crash", report.text()))
        _messages.tryEmit("Copied")
    }

    /** Looks up the lines of the last crash in the open sketch's last build. */
    fun explainCrash() {
        val crash = crash.value ?: return
        val fqbn = prefs.fqbn.value
        val dir = prefs.lastSketch.value?.let(::File)
        if (fqbn == null || dir == null) {
            _messages.tryEmit("Open the sketch and select its board first")
            return
        }
        _decoding.value = true
        val started = c.jobs.launch("Finding the crash") {
            try {
                _crashReport.value = c.crashDecoder.decode(crash, dir, fqbn)
            } catch (e: IOException) {
                _messages.tryEmit(e.message ?: "The crash could not be looked up")
            } finally {
                _decoding.value = false
            }
        }
        if (!started) {
            _decoding.value = false
            _messages.tryEmit("Another task is still running")
        }
    }

    fun setLineEnding(e: LineEnding) = prefs.lineEnding.set(e)
    fun setTimestamps(v: Boolean) = prefs.showTimestamps.set(v)
    fun setAutoScroll(v: Boolean) = prefs.autoScroll.set(v)
    fun setDtr(v: Boolean) = c.monitor.setDtr(v)
    fun setRts(v: Boolean) = c.monitor.setRts(v)
    fun clear() = c.monitor.clear()
    fun refreshPorts() = c.usbPorts.refresh()

    fun setPlotWindow(points: Int) {
        prefs.plotterWindow.set(points)
        synchronized(c.monitor.plotter) { c.monitor.plotter.capacity = points }
    }

    companion object {
        val BAUD_RATES = listOf(
            300, 1200, 2400, 4800, 9600, 19200, 38400, 57600, 74880, 115200, 230400, 250000,
            460800, 500000, 921600, 1000000, 2000000,
        )
    }
}
