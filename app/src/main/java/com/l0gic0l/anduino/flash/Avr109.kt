package com.l0gic0l.anduino.flash

import java.io.IOException

/**
 * AVR109 ("butterfly") uploader for boards with an ATmega32U4: Leonardo, Micro, Pro Micro and the like.
 * Their bootloader is a USB device of its own, which appears after the 1200 bps touch and stays for eight seconds.
 */
class Avr109(
    private val port: SerialTransport,
    private val log: (String) -> Unit = {},
    private val checkCancelled: () -> Unit = {},
) {
    private val reader = ByteReader(port)

    fun upload(image: ByteArray, onProgress: (Float) -> Unit) {
        port.setDtr(true)
        port.purgeInput()
        log("Connected to bootloader \"${identify()}\".")
        val signature = ask("s", 3) // the last byte comes first
        log("Device signature: %02X %02X %02X".format(signature[2], signature[1], signature[0]))
        val block = ask("b", 3)
        if (block[0] != 'Y'.code.toByte()) throw UploadException("This bootloader can't write blocks")
        val blockSize = ((block[1].toInt() and 0xFF) shl 8) or (block[2].toInt() and 0xFF)
        if (blockSize !in 2..1024) throw UploadException("The bootloader reports a block of $blockSize bytes")
        acknowledged("P".toByteArray(), "enter programming mode")

        val blocks = (image.size + blockSize - 1) / blockSize
        fun block(i: Int) = evenLength(image.copyOfRange(i * blockSize, minOf((i + 1) * blockSize, image.size)))
        for (i in 0 until blocks) {
            checkCancelled()
            val data = block(i)
            setAddress(i * blockSize)
            acknowledged(byteArrayOf('B'.code.toByte(), (data.size shr 8).toByte(), data.size.toByte(), FLASH) + data, "write at 0x%04x".format(i * blockSize))
            onProgress((i + 1f) / (blocks * 2))
        }
        for (i in 0 until blocks) {
            checkCancelled()
            val data = block(i)
            setAddress(i * blockSize)
            port.write(byteArrayOf('g'.code.toByte(), (data.size shr 8).toByte(), data.size.toByte(), FLASH))
            if (!reader.exactly(data.size, TIMEOUT_MS).contentEquals(data)) {
                throw UploadException("Verification failed at 0x%04x".format(i * blockSize))
            }
            onProgress((blocks + i + 1f) / (blocks * 2))
        }
        acknowledged("L".toByteArray(), "leave programming mode")
        // Leaves the bootloader for the sketch. The board may be gone before its answer arrives.
        try {
            acknowledged("E".toByteArray(), "start the sketch")
        } catch (_: IOException) {
        }
        log("${image.size} bytes written and verified.")
    }

    private fun identify(): String {
        var last: IOException? = null
        repeat(5) {
            checkCancelled()
            try {
                return String(ask("S", 7, timeoutMs = 500), Charsets.US_ASCII).trim()
            } catch (e: IOException) {
                last = e
                port.purgeInput()
            }
        }
        throw UploadException("Bootloader not responding. Double-tap RESET and upload again.", last)
    }

    private fun setAddress(byteAddress: Int) {
        val word = byteAddress / 2
        acknowledged(byteArrayOf('A'.code.toByte(), (word shr 8).toByte(), word.toByte()), "set the address")
    }

    private fun ask(command: String, answer: Int, timeoutMs: Int = TIMEOUT_MS): ByteArray {
        port.write(command.toByteArray(Charsets.US_ASCII))
        return reader.exactly(answer, timeoutMs)
    }

    private fun acknowledged(command: ByteArray, what: String) {
        port.write(command)
        val answer = reader.exactly(1, TIMEOUT_MS)[0]
        if (answer != '\r'.code.toByte()) throw IOException("Bootloader refused to $what (answer 0x%02x)".format(answer))
    }

    private companion object {
        const val FLASH = 'F'.code.toByte()
        const val TIMEOUT_MS = 2000
    }
}
