package com.l0gic0l.anduino.flash

import org.json.JSONObject
import java.io.IOException
import java.util.Base64

/**
 * Espressif's flasher stub, a small program that takes over from a chip's ROM for the upload. The files in
 * assets/esp-stubs are from esptool 5.7 as they are (Apache 2.0 or MIT, https://github.com/espressif/esp-flasher-stub).
 */
class EspStub(val segments: List<Pair<Long, ByteArray>>, val entry: Long) {
    companion object {
        fun parse(json: String): EspStub {
            val o = JSONObject(json)
            fun part(name: String) = o.getLong("${name}_start") to Base64.getDecoder().decode(o.getString(name))
            return EspStub(listOf(part("text"), part("data")), o.getLong("entry"))
        }
    }
}

/** One upload to a chip of the ESP32 family: with the stub where it runs, and with the ROM alone where it does not. */
class EspUpload(
    private val port: SerialTransport,
    private val loader: EspLoader,
    private val expected: EspChip,
    /** The stub of [expected], or null to do without. */
    private val stub: EspStub?,
    private val plan: EspFlashPlan,
    private val resetMode: EspLoader.ResetMode,
    private val log: (String) -> Unit,
    private val onStep: (String, Float?) -> Unit,
) {
    private val nativeUsb = port.usbVendorId == EspLoader.ESPRESSIF_VID

    fun run(images: List<EspLoader.Image>) {
        // Over the chip's own USB the ROM is not the slow part, and a reset there can lose the connection.
        if (stub == null || nativeUsb) return attempt(images, null)
        try {
            attempt(images, stub)
        } catch (e: UploadCancelledException) {
            throw e
        } catch (e: IOException) {
            // Before the stub runs, the ROM was all there was, and it would fail in the same way again.
            if (!stubTried) throw e
            log("The fast uploader failed (${e.message}). Once more without it...")
            port.setBaudRate(EspLoader.ROM_BAUD)
            attempt(images, null)
        }
    }

    private var stubTried = false

    private fun attempt(images: List<EspLoader.Image>, stub: EspStub?) {
        loader.connect(resetMode)
        val chip = loader.detectChip()
        log("Chip is ${chip.displayName}")
        if (chip != expected) {
            throw UploadException(
                "The connected chip is ${chip.displayName} but the sketch was compiled for ${expected.displayName}. Select the matching board.",
            )
        }
        if (stub != null) {
            stubTried = true
            loader.startStub(stub)
        } else {
            loader.spiAttach(chip)
        }
        val flashSize = plan.flashSizeBytes ?: (4L * 1024 * 1024)
        if (!nativeUsb && plan.uploadBaud != EspLoader.ROM_BAUD) loader.changeBaud(plan.uploadBaud)
        loader.setFlashParameters(flashSize)
        if (plan.eraseAll) loader.eraseFlash(chip, flashSize) { onStep("Erasing all flash", it) }
        loader.writeFlash(chip, images, isErased = plan.eraseAll) { onStep("Writing flash", it) }
    }
}
