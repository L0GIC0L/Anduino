package com.l0gic0l.anduino.core

import com.l0gic0l.anduino.cli.ArduinoCli
import com.l0gic0l.anduino.cli.CliException
import com.l0gic0l.anduino.env.LinuxEnv
import com.l0gic0l.anduino.flash.Avr109
import com.l0gic0l.anduino.flash.BuildProperties
import com.l0gic0l.anduino.flash.DfuSe
import com.l0gic0l.anduino.flash.EspChip
import com.l0gic0l.anduino.flash.EspFlashPlan
import com.l0gic0l.anduino.flash.EspLoader
import com.l0gic0l.anduino.flash.EspStub
import com.l0gic0l.anduino.flash.EspUpload
import com.l0gic0l.anduino.flash.FlashPlanParser
import com.l0gic0l.anduino.flash.IntelHex
import com.l0gic0l.anduino.flash.PicoBoot
import com.l0gic0l.anduino.flash.SamBa
import com.l0gic0l.anduino.flash.SamBaPlan
import com.l0gic0l.anduino.flash.SerialTransport
import com.l0gic0l.anduino.flash.Stk500v1
import com.l0gic0l.anduino.flash.Stk500v2
import com.l0gic0l.anduino.flash.Stm32Serial
import com.l0gic0l.anduino.flash.Uf2
import com.l0gic0l.anduino.flash.UploadCancelledException
import com.l0gic0l.anduino.flash.UploadException
import com.l0gic0l.anduino.flash.avrPageSize
import com.l0gic0l.anduino.serial.SerialMonitor
import com.l0gic0l.anduino.usb.UsbPortInfo
import com.l0gic0l.anduino.usb.UsbPorts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

/** Compile and upload, the two buttons of the IDE toolbar. */
class BuildActions(
    private val env: LinuxEnv,
    private val cli: ArduinoCli,
    private val usbPorts: UsbPorts,
    private val monitor: SerialMonitor,
    private val console: ConsoleLog,
    private val prefs: Prefs,
    private val fastBuild: FastBuild,
    /** Reads a text file among the app's assets. */
    private val asset: (String) -> String,
) {
    private val _problems = MutableStateFlow<List<Problem>>(emptyList())
    /** What the last build found wrong in the files of the sketch, errors first. */
    val problems: StateFlow<List<Problem>> = _problems.asStateFlow()

    fun clearProblems() {
        _problems.value = emptyList()
    }

    /** Compiles [sketchDir]; returns the guest build path on success, null on failure. */
    suspend fun compile(job: JobScope, sketchDir: File, fqbn: String): String? {
        val guestSketch = env.guestPath(sketchDir)?.let(env::sharedPath) ?: throw CliException("Sketch is outside the sketchbook")
        val buildPath = cli.buildPathFor(sketchDir.name, fqbn)
        job.step("Compiling ${sketchDir.name}")
        console.info("Compiling ${sketchDir.name} for $fqbn")
        if (!env.hostPath(buildPath).isDirectory) {
            console.info(
                "First build of this sketch for this board: every library and the core are compiled from " +
                    "scratch. Android's Linux layer makes each compiler step much slower than on a PC, so " +
                    "this can take a long time with big libraries. Later builds reuse the results.",
            )
        }
        clearProblems()
        val started = System.currentTimeMillis()
        var toolMissing = false
        val progress = CompileProgress(showCommands = prefs.verboseCompile.value)
        job.step("Preparing the compiler")
        fastBuild.prepare(prefs.fastCompile.value)
        // Paths are passed as Android paths (see LinuxEnv.sharedPath); show them the short way.
        val rootPrefix = env.rootPath
        // Always -v: otherwise arduino-cli is silent until the build ends.
        val code = cli.compile(guestSketch, fqbn, buildPath, prefs.warnings.value, verbose = true) {
            val d = progress.accept(it)
            if (d.show) console.append(if (it.text.contains(rootPrefix)) it.copy(text = it.text.replace(rootPrefix, "")) else it)
            d.step?.let(job::step)
            if (it.text.contains("is not exist")) toolMissing = true
        }
        if (code != 0 && toolMissing) {
            console.info("A compiler file is unreachable. Use Settings → Linux environment → Repair installed cores, then verify again.")
        }
        progress.finish()
        val sketchFiles = env.hostPath(guestSketch).path + "/"
        _problems.value = progress.problems.filter { it.path.startsWith(sketchFiles) }.sortedBy { !it.isError }
        val seconds = (System.currentTimeMillis() - started) / 1000
        // Everything needed to understand the build sits in its last lines.
        console.info(fastBuild.summary())
        progress.timeSummary { formatDuration(it) }.takeIf { it.isNotEmpty() }?.let { console.info("Time: $it") }
        return if (code == 0) {
            console.success(
                "Compilation finished in %s (%d files checked for libraries, %d compiled, %d reused).".format(
                    formatDuration(seconds), progress.checked, progress.compiled, progress.reused,
                ),
            )
            buildPath
        } else {
            val why = progress.failureSummary()
            if (why.isNotEmpty()) {
                console.error("Why it failed:")
                why.forEach { console.error("  " + it.replace(rootPrefix, "")) }
            }
            console.error("Compilation failed after ${formatDuration(seconds)} (exit code $code).")
            null
        }
    }

    suspend fun upload(job: JobScope, sketchDir: File, fqbn: String, port: String) {
        val buildPath = compile(job, sketchDir, fqbn) ?: return
        val guestSketch = env.sharedPath(env.guestPath(sketchDir)!!)

        if (port.startsWith(OTA_PREFIX)) {
            val host = port.removePrefix(OTA_PREFIX)
            job.step("Uploading over the network to $host")
            val code = cli.uploadNetwork(guestSketch, fqbn, buildPath, host, prefs.otaPassword.value) { console.append(it) }
            if (code == 0) console.success("Upload complete.") else console.error("Network upload failed (exit code $code).")
            return
        }

        job.step("Reading board upload settings")
        val props = cli.buildProperties(guestSketch, fqbn, buildPath)
        val tool = BuildProperties.uploadTool(props) ?: ""
        val protocol = props["upload.protocol"] ?: ""
        monitor.withPortReleased {
            when {
                tool.startsWith("esptool") && props["build.mcu"] == EspChip.ESP8266.mcu -> uploadEsp8266(job, props, buildPath, port)
                tool.startsWith("esptool") -> uploadEsp(job, props, buildPath, port)
                tool == "avrdude" && AvrProtocol.of(protocol) != null ->
                    uploadAvr(job, props, buildPath, port, AvrProtocol.of(protocol)!!)
                tool in BOSSAC_TOOLS && props["build.mcu"] in SAMD_CORES -> uploadSamd(job, props, buildPath, port)
                tool in PICO_TOOLS -> uploadPico(job, props, buildPath, port)
                tool == STM32_TOOL && protocol == "serial" -> uploadStm32Serial(job, props, buildPath, port)
                tool == STM32_TOOL && protocol == "dfu" -> uploadStm32Dfu(job, props, buildPath, port)
                // The other methods need a programmer or the drive of a Nucleo.
                tool == STM32_TOOL || tool in STM32_OTHER_TOOLS -> throw UploadException(
                    "Anduino uploads to STM32 boards over their built-in boot loader. In the board's options, set the upload method to " +
                        "\"STM32CubeProgrammer (Serial)\" for a serial adapter or \"STM32CubeProgrammer (DFU)\" for the board's own USB.",
                )
                else -> throw UploadException(
                    "This board uploads with \"$tool\" ($protocol), which has no Android implementation yet. " +
                        "The compiled files are in ${env.hostPath(buildPath)}; use Export binary to share them.",
                )
            }
        }
    }

    // ------------------------------------------------------------------ ESP32

    private fun espPlan(props: Map<String, String>, buildPath: String): EspFlashPlan {
        val mcu = props["build.mcu"] ?: throw UploadException("Board has no build.mcu property")
        val flashArgs = env.hostPath("$buildPath/flash_args")
        var (segments, size) = if (flashArgs.isFile) {
            FlashPlanParser.parseFlashArgs(flashArgs.readText(), buildPath)
        } else {
            emptyList<com.l0gic0l.anduino.flash.FlashSegment>() to null
        }
        var erase = props["upload.erase_cmd"]?.trim() == "-e"
        if (segments.isEmpty()) {
            val pattern = props["tools.esptool_py.upload.pattern_args"] ?: props["upload.pattern_args"] ?: ""
            val parsed = FlashPlanParser.parseEsptoolArgs(pattern)
            segments = parsed.first
            size = parsed.second
            erase = erase || parsed.third
        }
        if (segments.isEmpty()) throw UploadException("Could not determine what to flash (no flash_args in build output)")
        return EspFlashPlan(
            mcu = mcu,
            segments = segments,
            flashSizeBytes = size ?: FlashPlanParser.parseSize(props["build.flash_size"]),
            eraseAll = erase,
            uploadBaud = props["upload.speed"]?.toIntOrNull() ?: 921600,
        )
    }

    private suspend fun uploadEsp(job: JobScope, props: Map<String, String>, buildPath: String, port: String) {
        val plan = espPlan(props, buildPath)
        val expected = EspChip.fromMcu(plan.mcu)
            ?: throw UploadException("Native upload for ${plan.mcu} is not supported yet.")
        val images = plan.segments.map { seg ->
            val f = env.hostPath(seg.path)
            if (!f.isFile) throw UploadException("Missing build output ${seg.path}")
            EspLoader.Image(seg.address, f.readBytes(), f.name)
        }

        var device = port
        var resetMode = EspLoader.ResetMode.DEFAULT
        if (props["upload.use_1200bps_touch"] == "true") {
            device = touch(job, props, port, "Hold BOOT and tap RESET, then retry.")
            resetMode = EspLoader.ResetMode.NO_RESET
        }

        job.step("Connecting to ${expected.displayName}", null)
        val transport = usbPorts.open(device, EspLoader.ROM_BAUD)
        val coroutineJob = coroutineContext[Job]
        try {
            withContext(Dispatchers.IO) {
                val loader = EspLoader(
                    transport,
                    log = { console.info(it) },
                    checkCancelled = { if (coroutineJob?.isActive == false) throw UploadCancelledException() },
                )
                val stub = runCatching { EspStub.parse(asset("esp-stubs/${expected.mcu}.json")) }.getOrNull()
                EspUpload(transport, loader, expected, stub, plan, resetMode, { console.info(it) }, job::step).run(images)
                val nativeUsb = transport.usbVendorId == EspLoader.ESPRESSIF_VID
                if (transport.usbProductId == 0x0002 && nativeUsb) {
                    console.info("Board is in USB download mode: press RESET to start the new firmware.")
                } else {
                    loader.hardReset(usesUsb = nativeUsb)
                }
            }
            console.success("Upload complete.")
        } finally {
            transport.close()
        }
    }

    // ------------------------------------------------------------------ AVR

    private suspend fun uploadAvr(job: JobScope, props: Map<String, String>, buildPath: String, port: String, protocol: AvrProtocol) {
        val hex = output(props, buildPath, "hex")
        val image = IntelHex.parse(hex.readText())
        val pageSize = avrPageSize(props["build.mcu"])
        var device = port
        if (props["upload.use_1200bps_touch"] == "true") {
            console.info("The board comes back as another USB device now. If Android asks, allow it within 8 seconds.")
            device = touch(job, props, port, "Double-tap RESET, then retry.")
        }
        job.step("Uploading ${image.size} bytes")
        val baud = props["upload.speed"]?.toIntOrNull() ?: 115200
        withUploader(device, baud) { transport, checkCancelled ->
            val log: (String) -> Unit = { console.info(it) }
            val progress: (Float) -> Unit = { job.step("Writing flash", it) }
            when (protocol) {
                AvrProtocol.STK500V1 -> Stk500v1(transport, log, checkCancelled = checkCancelled).upload(image, pageSize, progress)
                AvrProtocol.STK500V2 -> Stk500v2(transport, log, checkCancelled = checkCancelled).upload(image, pageSize, progress)
                AvrProtocol.AVR109 -> Avr109(transport, log, checkCancelled).upload(image, progress)
            }
        }
    }

    // ------------------------------------------------------------------ ESP8266

    private suspend fun uploadEsp8266(job: JobScope, props: Map<String, String>, buildPath: String, port: String) {
        val file = output(props, buildPath, "bin")
        job.step("Connecting to ESP8266", null)
        withUploader(port, EspLoader.ROM_BAUD) { transport, checkCancelled ->
            val loader = EspLoader(transport, log = { console.info(it) }, checkCancelled = checkCancelled)
            loader.connect()
            val chip = loader.detectChip()
            if (chip != EspChip.ESP8266) {
                throw UploadException("The connected chip is ${chip.displayName} but the sketch was compiled for ESP8266. Select the matching board.")
            }
            loader.writeFlashPlain(EspLoader.Image(0, file.readBytes(), file.name)) { p -> job.step("Writing flash", p) }
            loader.hardReset(usesUsb = false)
        }
    }

    // ------------------------------------------------------------------ SAMD21 and SAMD51

    private suspend fun uploadSamd(job: JobScope, props: Map<String, String>, buildPath: String, port: String) {
        val file = output(props, buildPath, "bin")
        val plan = SamBaPlan.of(props)
        var device = port
        if (props["upload.use_1200bps_touch"] == "true") {
            console.info("The board comes back as another USB device now. If Android asks, allow it.")
            device = touch(job, props, port, "Double-tap RESET, pick the board's new port and retry.")
        }
        job.step("Uploading ${file.length()} bytes")
        withUploader(device, props["upload.speed"]?.toIntOrNull() ?: 115200) { transport, checkCancelled ->
            SamBa(transport, { console.info(it) }, checkCancelled).upload(file.readBytes(), plan.offset, plan.eraseAll) { job.step("Writing flash", it) }
        }
    }

    // ------------------------------------------------------------------ RP2040 and RP2350

    private suspend fun uploadPico(job: JobScope, props: Map<String, String>, buildPath: String, port: String) {
        val image = Uf2.parse(output(props, buildPath, "uf2").readBytes())
        var device = port
        val inBootLoader = usbPorts.ports.value.firstOrNull { it.deviceName == port }?.let { PicoBoot.isBootLoader(it.vendorId, it.productId) } == true
        if (!inBootLoader) {
            console.info("The board comes back as another USB device now. If Android asks, allow it.")
            device = touch(
                job, props + ("upload.wait_for_upload_port" to "true"), port,
                "Unplug it, hold BOOTSEL while you plug it in again, then retry.",
            ) { PicoBoot.isBootLoader(it.vendorId, it.productId) }
        }
        job.step("Uploading ${image.size / 1024} KB")
        val transport = usbPorts.openPico(device)
        val coroutineJob = coroutineContext[Job]
        try {
            withContext(Dispatchers.IO) {
                PicoBoot(transport) { if (coroutineJob?.isActive == false) throw UploadCancelledException() }
                    .upload(image) { job.step("Writing flash", it) }
            }
            console.success("Upload complete.")
        } finally {
            transport.close()
        }
    }

    // ------------------------------------------------------------------ STM32

    private fun stm32Start(props: Map<String, String>) = number(props["upload.start"]) ?: Stm32Serial.FLASH

    private fun stm32Offset(props: Map<String, String>) = number(props["build.flash_offset"])?.toInt() ?: 0

    private fun number(text: String?): Long? = text?.trim()?.let { if (it.startsWith("0x", true)) it.drop(2).toLongOrNull(16) else it.toLongOrNull() }

    private suspend fun uploadStm32Serial(job: JobScope, props: Map<String, String>, buildPath: String, port: String) {
        val file = output(props, buildPath, "bin")
        if (isDfu(port)) {
            throw UploadException("The selected port is the board's USB boot loader. Set the upload method to \"STM32CubeProgrammer (DFU)\", or pick a serial adapter.")
        }
        job.step("Connecting to STM32", null)
        withUploader(port, STM32_BAUD, evenParity = true) { transport, checkCancelled ->
            Stm32Serial(transport, { console.info(it) }, checkCancelled = checkCancelled)
                .upload(file.readBytes(), stm32Offset(props), stm32Start(props)) { job.step("Writing flash", it) }
        }
        console.info("Set BOOT0 back to 0, or the boot loader starts again at the next reset.")
    }

    private suspend fun uploadStm32Dfu(job: JobScope, props: Map<String, String>, buildPath: String, port: String) {
        val file = output(props, buildPath, "bin")
        var device = port
        if (!isDfu(port)) {
            job.step("Waiting for the boot loader", null)
            console.info("Hold BOOT0 and tap RESET, or plug the board in with BOOT0 at 1. If Android asks, allow the device.")
            device = usbPorts.awaitNewPort(emptySet(), { DfuSe.isBootLoader(it.vendorId, it.productId) }, 30_000)?.deviceName
                ?: throw UploadException("The board did not show up in its boot loader. Hold BOOT0, tap RESET and retry.")
        }
        job.step("Uploading ${file.length() / 1024} KB", null)
        val transport = usbPorts.openDfu(device)
        val coroutineJob = coroutineContext[Job]
        try {
            withContext(Dispatchers.IO) {
                DfuSe(transport, { console.info(it) }) { if (coroutineJob?.isActive == false) throw UploadCancelledException() }
                    .upload(file.readBytes(), Stm32Serial.FLASH + stm32Offset(props), stm32Start(props)) { job.step("Writing flash", it) }
            }
            console.success("Upload complete.")
        } finally {
            transport.close()
        }
    }

    private fun isDfu(port: String) =
        usbPorts.ports.value.firstOrNull { it.deviceName == port }?.let { DfuSe.isBootLoader(it.vendorId, it.productId) } == true

    // ------------------------------------------------------------------ shared

    private fun output(props: Map<String, String>, buildPath: String, extension: String): File {
        val project = props["build.project_name"] ?: throw UploadException("Missing build.project_name")
        return env.hostPath("$buildPath/$project.$extension").also { if (!it.isFile) throw UploadException("Missing ${it.name}") }
    }

    /**
     * Opens and closes [port] at 1200 bps, which tells boards with native USB to restart in their bootloader. Returns
     * the port of the bootloader, which most of them show as a new device.
     */
    private suspend fun touch(job: JobScope, props: Map<String, String>, port: String, hint: String, isWanted: (UsbPortInfo) -> Boolean = { true }): String {
        job.step("Resetting board into bootloader (1200 bps touch)")
        val before = usbPorts.ports.value.map { it.deviceName }.toSet() - port
        runCatching { usbPorts.open(port, 1200).apply { setDtr(false) }.close() }
        delay(500)
        if (props["upload.wait_for_upload_port"] != "true") return port
        return usbPorts.awaitNewPort(before, isWanted)?.deviceName ?: throw UploadException("Board did not reappear in bootloader mode. $hint")
    }

    private suspend fun withUploader(port: String, baud: Int, evenParity: Boolean = false, block: (SerialTransport, checkCancelled: () -> Unit) -> Unit) {
        val transport = usbPorts.open(port, baud, evenParity)
        val coroutineJob = coroutineContext[Job]
        try {
            withContext(Dispatchers.IO) { block(transport) { if (coroutineJob?.isActive == false) throw UploadCancelledException() } }
            console.success("Upload complete.")
        } finally {
            transport.close()
        }
    }

    /** The bootloader protocols of AVR boards, by avrdude's name for the programmer. */
    private enum class AvrProtocol(vararg val names: String) {
        STK500V1("arduino", "stk500", "stk500v1"), STK500V2("wiring", "stk500v2"), AVR109("avr109");

        companion object {
            fun of(name: String) = entries.firstOrNull { name in it.names }
        }
    }

    companion object {
        const val OTA_PREFIX = "ota:"
        /** The cores of Arduino and Adafruit for SAMD boards. The MKR Vidor has one of its own, for its FPGA. */
        private val BOSSAC_TOOLS = setOf("bossac", "bossac18")
        /** What the SAMD cores call their processors; other boards that upload with bossac need another offset and chip. */
        private val SAMD_CORES = setOf("cortex-m0plus", "cortex-m4")
        /** What the cores for the Raspberry Pi Pico upload with. */
        private val PICO_TOOLS = setOf("uf2conv", "rp2040load", "picotool")

        private const val STM32_TOOL = "stm32CubeProg"
        private val STM32_OTHER_TOOLS = setOf("massStorageCopy", "bmp_upload", "hid_upload", "maple_upload", "openocd_upload")
        /** What ST's own programmer uses. */
        private const val STM32_BAUD = 115200

        fun formatDuration(seconds: Long): String =
            if (seconds < 60) "$seconds s" else "%d min %02d s".format(seconds / 60, seconds % 60)
    }
}
