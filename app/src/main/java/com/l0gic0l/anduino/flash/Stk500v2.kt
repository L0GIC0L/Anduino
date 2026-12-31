package com.l0gic0l.anduino.flash

import java.io.IOException

/**
 * STK500 v2 uploader as spoken by the bootloader of the Mega 2560 and Mega ADK (avrdude `-c wiring`).
 * Each message is framed as 0x1B, sequence number, length (2), 0x0E, body, XOR of all of it.
 */
class Stk500v2(
    private val port: SerialTransport,
    private val log: (String) -> Unit = {},
    private val sleep: (Long) -> Unit = { Thread.sleep(it) },
    private val checkCancelled: () -> Unit = {},
) {
    private val reader = ByteReader(port)
    private var sequence = 0

    fun upload(image: ByteArray, pageSize: Int = 256, onProgress: (Float) -> Unit) {
        resetByDtr(port, sleep)
        signOn()
        command(byteArrayOf(CMD_ENTER_PROGMODE_ISP, 200.toByte(), 100, 25, 32, 0, 0x53, 3, 0xAC.toByte(), 0x53, 0, 0))
        val signature = (0..2).map { command(byteArrayOf(CMD_READ_SIGNATURE_ISP, 4, 0x30, 0, it.toByte(), 0))[2] }
        log("Device signature: %02X %02X %02X".format(signature[0], signature[1], signature[2]))
        val pages = (image.size + pageSize - 1) / pageSize
        for (p in 0 until pages) {
            checkCancelled()
            val page = image.copyOfRange(p * pageSize, minOf((p + 1) * pageSize, image.size)).let(::evenLength)
            loadAddress(p * pageSize)
            command(
                byteArrayOf(CMD_PROGRAM_FLASH_ISP, (page.size shr 8).toByte(), page.size.toByte(), 0xC1.toByte(), 10, 0x40, 0x4C, 0x20, 0, 0) + page,
            )
            onProgress((p + 1f) / (pages * 2))
        }
        for (p in 0 until pages) {
            checkCancelled()
            val page = image.copyOfRange(p * pageSize, minOf((p + 1) * pageSize, image.size)).let(::evenLength)
            loadAddress(p * pageSize)
            // Command, status, the data, status.
            val reply = command(byteArrayOf(CMD_READ_FLASH_ISP, (page.size shr 8).toByte(), page.size.toByte(), 0x20))
            if (reply.size < page.size + 2 || !reply.copyOfRange(2, 2 + page.size).contentEquals(page)) {
                throw UploadException("Verification failed at 0x%05x".format(p * pageSize))
            }
            onProgress((pages + p + 1f) / (pages * 2))
        }
        // The sketch starts now. An answer that is lost with the reset does no harm.
        try {
            command(byteArrayOf(CMD_LEAVE_PROGMODE_ISP, 1, 1))
        } catch (_: IOException) {
        }
        log("${image.size} bytes written and verified.")
    }

    private fun signOn() {
        var last: IOException? = null
        repeat(10) {
            checkCancelled()
            try {
                val reply = command(byteArrayOf(CMD_SIGN_ON), timeoutMs = 300)
                val name = if (reply.size > 3) String(reply, 3, reply.size - 3, Charsets.US_ASCII) else ""
                log("In sync with bootloader ($name).")
                return
            } catch (e: IOException) {
                last = e
                port.purgeInput()
            }
        }
        throw UploadException("Bootloader not responding (not in sync). Check the board type and port.", last)
    }

    /** Flash is addressed in words; the top bit says that the address may lie beyond the first 128 KB. */
    private fun loadAddress(byteAddress: Int) {
        val word = byteAddress / 2
        command(byteArrayOf(CMD_LOAD_ADDRESS, (word ushr 24 or 0x80).toByte(), (word ushr 16).toByte(), (word ushr 8).toByte(), word.toByte()))
    }

    /** Sends [body] and returns the body of the answer, whose status must be OK. */
    private fun command(body: ByteArray, timeoutMs: Int = 2000): ByteArray {
        val seq = sequence
        sequence = (sequence + 1) and 0xFF
        val message = byteArrayOf(MESSAGE_START, seq.toByte(), (body.size shr 8).toByte(), body.size.toByte(), TOKEN) + body
        port.write(message + xor(message))

        val deadline = System.currentTimeMillis() + timeoutMs
        while (true) {
            val left = (deadline - System.currentTimeMillis()).toInt()
            if (left <= 0) throw IOException("Timeout")
            // Anything before the start of a message is noise, such as the last output of the sketch.
            if (reader.exactly(1, left)[0] != MESSAGE_START) continue
            val head = reader.exactly(4, maxOf(left, 100))
            if (head[3] != TOKEN) continue
            val size = ((head[1].toInt() and 0xFF) shl 8) or (head[2].toInt() and 0xFF)
            if (size > MAX_BODY) continue
            val rest = reader.exactly(size + 1, maxOf(left, 500))
            val reply = rest.copyOf(size)
            if (xor(byteArrayOf(MESSAGE_START) + head + reply) != rest[size]) throw IOException("Bad checksum in the bootloader's answer")
            if (head[0] != seq.toByte()) continue // the answer to an earlier try
            if (reply.size < 2 || reply[0] != body[0]) throw IOException("Unexpected answer from the bootloader")
            if (reply[1] != STATUS_OK) throw IOException("Bootloader refused command 0x%02x (status 0x%02x)".format(body[0], reply[1]))
            return reply
        }
    }

    companion object {
        const val MESSAGE_START: Byte = 0x1B
        const val TOKEN: Byte = 0x0E
        const val STATUS_OK: Byte = 0
        const val CMD_SIGN_ON: Byte = 0x01
        const val CMD_LOAD_ADDRESS: Byte = 0x06
        const val CMD_ENTER_PROGMODE_ISP: Byte = 0x10
        const val CMD_LEAVE_PROGMODE_ISP: Byte = 0x11
        const val CMD_PROGRAM_FLASH_ISP: Byte = 0x13
        const val CMD_READ_FLASH_ISP: Byte = 0x14
        const val CMD_READ_SIGNATURE_ISP: Byte = 0x1B
        private const val MAX_BODY = 512

        fun xor(data: ByteArray): Byte = data.fold(0) { acc, b -> acc xor b.toInt() }.toByte()
    }
}
