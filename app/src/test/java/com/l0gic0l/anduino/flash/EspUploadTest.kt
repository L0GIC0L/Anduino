package com.l0gic0l.anduino.flash

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Uploads with the flasher stub and without it. Robolectric is here for its JSON. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class EspUploadTest {
    private val images = listOf(
        EspLoader.Image(0x1000, ByteArray(20_001) { i -> ((i * i * 31 + i / 7) % 256).toByte() }, "bootloader"),
        EspLoader.Image(0x8000, ByteArray(3072) { 0xAA.toByte() }, "partitions"),
        EspLoader.Image(0x10000, ByteArray(300_000) { i -> if (i % 5 != 0) ((i * 2654435761) shr 13).toByte() else 0 }, "app"),
    )
    private val log = mutableListOf<String>()
    private var time = 0L

    private fun stub(chip: EspChip) = EspStub.parse(File("src/main/assets/esp-stubs/${chip.mcu}.json").readText())

    private fun upload(rom: FakeEspRom, chip: EspChip, eraseAll: Boolean = false, images: List<EspLoader.Image> = this.images) {
        rom.trace.clear()
        // Every look at the clock takes a while, so that waiting for a silent chip ends.
        val loader = EspLoader(rom, log = { log += it }, sleep = {}, clock = { time += 5; time })
        val plan = EspFlashPlan(mcu = chip.mcu, segments = emptyList(), flashSizeBytes = 4L shl 20, eraseAll = eraseAll, uploadBaud = 921_600)
        EspUpload(rom, loader, chip, stub(chip), plan, EspLoader.ResetMode.DEFAULT, { log += it }, { _, _ -> }).run(images)
    }

    private fun assertWritten(rom: FakeEspRom) = images.forEach { image ->
        assertTrue(image.name, image.data.indices.all { rom.flash[image.address + it] == image.data[it] })
    }

    /**
     * The files are what esptool 5.7 sent to a simulated chip for these images with `-b 921600 write-flash -e -z`.
     * Another version of zlib may compress a little differently, so the compressed blocks count only as such.
     */
    @Test
    fun sendsWhatEsptoolSends() {
        for (chip in listOf(EspChip.ESP32, EspChip.ESP32_C3)) {
            val rom = FakeEspRom(chip)
            upload(rom, chip, eraseAll = true)
            fun List<String>.comparable() = map { if (it.startsWith("11 ")) "11" else it.trim() }
            assertEquals(File("src/test/resources/esptool/${chip.mcu}.txt").readLines().comparable(), rom.trace.comparable())
            assertWritten(rom)
            assertEquals(921_600, rom.baud)
        }
    }

    @Test
    fun everyStubCanBeRead() {
        val chips = EspChip.entries.filter { File("src/main/assets/esp-stubs/${it.mcu}.json").exists() }
        assertEquals(EspChip.entries - EspChip.ESP32_P4 - EspChip.ESP8266, chips)
        chips.forEach { assertTrue(stub(it).segments.all { (address, bytes) -> address > 0 && bytes.isNotEmpty() }) }
    }

    @Test
    fun whatIsThereAlreadyIsNotWrittenAgain() {
        val rom = FakeEspRom(EspChip.ESP32_S3)
        upload(rom, EspChip.ESP32_S3)
        val app = images.last().let { EspLoader.Image(it.address, it.data.copyOf().also { d -> d[1000] = 1 }, "app") }
        upload(rom, EspChip.ESP32_S3, images = images.dropLast(1) + app)
        assertEquals(1, rom.trace.count { it.startsWith("10 ") })
        assertEquals(1.toByte(), rom.flash[app.address + 1000])
        assertTrue("bootloader has not changed." in log)
    }

    @Test
    fun aStubThatDoesNotStartIsDoneWithout() {
        val rom = FakeEspRom(EspChip.ESP32).apply { stubStarts = false }
        upload(rom, EspChip.ESP32)
        assertWritten(rom)
        assertTrue(rom.spiAttached)
    }

    @Test
    fun aStubThatFallsSilentIsDoneWithout() {
        val rom = FakeEspRom(EspChip.ESP32_C3).apply { stubDiesAfter = 1 }
        upload(rom, EspChip.ESP32_C3)
        assertWritten(rom)
        assertFalse(rom.stubRuns)
    }

    @Test
    fun theRomErasesEverythingToo() {
        // The chip's own USB, where the stub stays out of it.
        val rom = FakeEspRom(EspChip.ESP32_C3, EspLoader.ESPRESSIF_VID, EspLoader.USB_JTAG_SERIAL_PID)
        rom.flash[0x3FFFFF] = 7
        rom.flash[0x200000] = 7
        upload(rom, EspChip.ESP32_C3)
        assertEquals(7.toByte(), rom.flash[0x200000])
        upload(rom, EspChip.ESP32_C3, eraseAll = true)
        assertEquals(null, rom.flash[0x200000])
        assertEquals(null, rom.flash[0x3FFFFF])
        assertWritten(rom)
        assertTrue(rom.trace.none { it.startsWith("07") })
        assertEquals(115_200, rom.baud)
    }
}
