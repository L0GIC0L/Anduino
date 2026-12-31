package com.l0gic0l.anduino.flash

import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The bulk endpoints of the boot loader's own USB interface. */
interface PicoTransport {
    /** True for the RP2350, false for the RP2040. */
    val rp2350: Boolean

    @Throws(IOException::class)
    fun write(data: ByteArray, timeoutMs: Int)

    /** Waits for the empty packet that ends a command. */
    @Throws(IOException::class)
    fun awaitEnd(timeoutMs: Int)

    /** The 16 bytes of the last command's status, or null when the board does not answer. */
    fun status(): ByteArray?

    /** Ends what is left of an earlier command. */
    fun reset()
}

/**
 * Uploads to the boot loader in the ROM of the RP2040 and RP2350 over its PICOBOOT interface, described in section 2.8.5
 * of the RP2040 datasheet and 5.6 of the RP2350's. No file has to be copied to the drive that the board shows.
 */
class PicoBoot(private val transport: PicoTransport, private val checkCancelled: () -> Unit = {}) {
    private var token = 1

    fun upload(image: Uf2, progress: (Float) -> Unit) {
        val fits = when (image.family) {
            null -> true
            Uf2.RP2040 -> !transport.rp2350
            Uf2.RP2350_ARM, Uf2.RP2350_RISCV -> transport.rp2350
            else -> false
        }
        if (!fits) {
            throw UploadException("The connected chip is an ${if (transport.rp2350) "RP2350" else "RP2040"}, but the sketch was compiled for another one. Select the matching board.")
        }
        if (image.sectors.keys.any { it !in FLASH_START until FLASH_END }) throw UploadException("This file does not go into flash")
        transport.reset()
        // Takes the drive away as well, so that nothing else writes in the meantime.
        command(EXCLUSIVE_ACCESS, 1, byteArrayOf(EXCLUSIVE_AND_EJECT))
        command(EXIT_XIP, 0)
        var done = 0
        for ((address, data) in image.sectors) {
            checkCancelled()
            command(FLASH_ERASE, 8, words(address, Uf2.SECTOR.toLong()))
            command(WRITE, 8, words(address, Uf2.SECTOR.toLong()), data)
            progress(++done / image.sectors.size.toFloat())
        }
        if (transport.rp2350) command(REBOOT2, 16, words(0, REBOOT_DELAY_MS, 0, 0)) else command(REBOOT, 12, words(0, RP2040_STACK, REBOOT_DELAY_MS))
    }

    private fun command(id: Int, argsSize: Int, args: ByteArray = ByteArray(0), data: ByteArray? = null) {
        val packet = ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(MAGIC).putInt(token++).put(id.toByte()).put(argsSize.toByte()).putShort(0).putInt(data?.size ?: 0).put(args)
        try {
            transport.write(packet.array(), TIMEOUT_MS)
            data?.let { transport.write(it, TIMEOUT_MS) }
            transport.awaitEnd(TIMEOUT_MS)
        } catch (e: IOException) {
            val code = transport.status()?.takeIf { it.size >= 8 }?.let { ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).getInt(4) }
            throw UploadException("The boot loader refused to ${NAMES[id]}" + (code?.takeIf { it != 0 }?.let { " (${REASONS[it] ?: "error $it"})" }.orEmpty()), e)
        }
    }

    private fun words(vararg values: Long): ByteArray =
        ByteBuffer.allocate(values.size * 4).order(ByteOrder.LITTLE_ENDIAN).apply { values.forEach { putInt(it.toInt()) } }.array()

    companion object {
        const val VENDOR = 0x2E8A
        const val PRODUCT_RP2040 = 0x0003
        const val PRODUCT_RP2350 = 0x000F

        const val MAGIC = 0x431FD10B
        const val EXCLUSIVE_ACCESS = 0x1
        const val REBOOT = 0x2
        const val FLASH_ERASE = 0x3
        const val WRITE = 0x5
        const val EXIT_XIP = 0x6
        const val REBOOT2 = 0xA

        private const val EXCLUSIVE_AND_EJECT: Byte = 2
        private const val FLASH_START = 0x10000000L
        private const val FLASH_END = 0x12000000L
        private const val RP2040_STACK = 0x20042000L
        private const val REBOOT_DELAY_MS = 500L
        private const val TIMEOUT_MS = 5000

        private val NAMES = mapOf(
            EXCLUSIVE_ACCESS to "start", REBOOT to "restart", REBOOT2 to "restart", FLASH_ERASE to "erase flash", WRITE to "write flash",
            EXIT_XIP to "free the flash",
        )
        private val REASONS = mapOf(4 to "wrong address", 5 to "wrong alignment", 7 to "it is restarting", 10 to "not permitted")

        fun isBootLoader(vendor: Int, product: Int) = vendor == VENDOR && (product == PRODUCT_RP2040 || product == PRODUCT_RP2350)
    }
}
