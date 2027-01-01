package com.l0gic0l.anduino.flash

/**
 * Uploads to the boot loader in the ROM of an STM32 over a serial port, as described in ST's AN3155. The port has to be
 * open with even parity. Only the pages that the sketch needs are erased, as stm32flash does it.
 */
class Stm32Serial(
    private val transport: SerialTransport,
    private val log: (String) -> Unit = {},
    private val connectTimeoutMs: Int = 30_000,
    private val checkCancelled: () -> Unit = {},
) {
    private var commands = emptySet<Int>()

    /** Writes [image] [offset] bytes into flash, checks it and starts it at [start]. */
    fun upload(image: ByteArray, offset: Int, start: Long, progress: (Float) -> Unit) {
        connect()
        val chip = chipId()
        log("STM32 with chip ID 0x%03X".format(chip))
        // Some chips write 32 bytes at once, and no page is smaller than that.
        val data = image.copyOf((image.size + 31) / 32 * 32).also { it.fill(-1, image.size) }
        erase(chip, offset, data.size)
        val blocks = data.indices step BLOCK
        for (at in blocks) {
            checkCancelled()
            val block = data.copyOfRange(at, minOf(at + BLOCK, data.size))
            command(WRITE, "write flash")
            sendChecked(address(FLASH + offset + at), "write at 0x%08X".format(FLASH + offset + at))
            sendChecked(byteArrayOf((block.size - 1).toByte()) + block, "write at 0x%08X".format(FLASH + offset + at))
            progress((at + block.size) * WRITE_SHARE / data.size)
        }
        for (at in blocks) {
            checkCancelled()
            val size = minOf(BLOCK, data.size - at)
            command(READ, "read flash")
            sendChecked(address(FLASH + offset + at), "read at 0x%08X".format(FLASH + offset + at))
            val n = (size - 1).toByte()
            transport.write(byteArrayOf(n, n.toInt().inv().toByte()))
            expectAck("read flash")
            if (!read(size, TIMEOUT_MS).contentEquals(data.copyOfRange(at, at + size))) {
                throw UploadException("Verification failed at 0x%08X".format(FLASH + offset + at))
            }
            progress(WRITE_SHARE + (at + size) * (1 - WRITE_SHARE) / data.size)
        }
        command(GO, "start the sketch")
        sendChecked(address(start), "start the sketch")
    }

    private fun connect() {
        transport.setDtr(false)
        transport.setRts(false)
        val deadline = System.nanoTime() + connectTimeoutMs * 1_000_000L
        var told = false
        do {
            checkCancelled()
            transport.purgeInput()
            transport.write(byteArrayOf(SYNC))
            val answer = readOrNull(1, SYNC_TIMEOUT_MS)?.single()
            // A boot loader that is already in step refuses the byte. A sketch that is running may send either by chance.
            if (answer == ACK || answer == NACK) {
                transport.purgeInput()
                runCatching { command(GET, "answer"); read(read(1, TIMEOUT_MS).single().toInt() + 1, TIMEOUT_MS).also { expectAck("answer") } }
                    .onSuccess { commands = it.drop(1).map { c -> c.toInt() and 0xFF }.toSet() }
                if (GET in commands) return
            }
            if (!told) log("Waiting for the boot loader. Set BOOT0 to 1 (or hold the BOOT0 button) and press RESET.")
            told = true
        } while (System.nanoTime() < deadline)
        throw UploadException(
            "The boot loader does not answer. Set BOOT0 to 1, press RESET and retry. The adapter belongs on the pins of " +
                "USART1 (PA9 and PA10 on most chips).",
        )
    }

    private fun chipId(): Int {
        command(GET_ID, "tell its chip")
        val id = read(read(1, TIMEOUT_MS).single().toInt() + 1, TIMEOUT_MS)
        expectAck("tell its chip")
        return id.fold(0) { all, b -> (all shl 8) or (b.toInt() and 0xFF) }
    }

    private fun erase(chip: Int, offset: Int, size: Int) {
        val extended = ERASE_EXTENDED in commands
        val sizes = pageSizes(chip)
        if (sizes == null) {
            // Erasing everything would take the boot loader in front of the sketch along.
            if (offset != 0) throw UploadException("The pages of this chip are not known, so its boot loader could not be kept")
            log("Erasing the whole chip")
            command(if (extended) ERASE_EXTENDED else ERASE, "erase flash")
            transport.write(if (extended) byteArrayOf(-1, -1, 0) else byteArrayOf(-1, 0))
            expectAck("erase flash", ERASE_ALL_TIMEOUT_MS)
            return
        }
        val pages = pages(sizes, offset, size)
        log("Erasing ${pages.count()} ${if (pages.count() == 1) "page" else "pages"}")
        for (part in pages.chunked(if (extended) 512 else 128)) {
            checkCancelled()
            command(if (extended) ERASE_EXTENDED else ERASE, "erase flash")
            val numbers = listOf(part.size - 1) + part
            sendChecked(
                numbers.flatMap { if (extended) listOf((it shr 8).toByte(), it.toByte()) else listOf(it.toByte()) }.toByteArray(),
                "erase flash", ERASE_ALL_TIMEOUT_MS,
            )
        }
    }

    private fun command(id: Int, what: String) {
        transport.write(byteArrayOf(id.toByte(), id.inv().toByte()))
        expectAck(what)
    }

    private fun sendChecked(data: ByteArray, what: String, timeoutMs: Int = TIMEOUT_MS) {
        transport.write(data + data.fold(0) { x, b -> x xor b.toInt() }.toByte())
        expectAck(what, timeoutMs)
    }

    private fun expectAck(what: String, timeoutMs: Int = TIMEOUT_MS) {
        when (val answer = read(1, timeoutMs).single()) {
            ACK -> Unit
            NACK -> throw UploadException("The boot loader refused to $what. The flash may be protected against reading or writing.")
            else -> throw UploadException("Unexpected answer 0x%02X from the boot loader".format(answer))
        }
    }

    private fun address(value: Long) = ByteArray(4) { (value shr (24 - 8 * it)).toByte() }

    private fun read(size: Int, timeoutMs: Int) = readOrNull(size, timeoutMs) ?: throw UploadException("The boot loader stopped answering")

    private fun readOrNull(size: Int, timeoutMs: Int): ByteArray? {
        val all = ByteArray(size)
        var n = 0
        val deadline = System.nanoTime() + timeoutMs * 1_000_000L
        while (n < size) {
            checkCancelled()
            val left = (deadline - System.nanoTime()) / 1_000_000
            if (left <= 0) return null
            val part = ByteArray(size - n)
            val got = transport.read(part, minOf(left.toInt().coerceAtLeast(1), 200))
            part.copyInto(all, n, 0, got)
            n += got
        }
        return all
    }

    companion object {
        const val FLASH = 0x08000000L
        private const val SYNC: Byte = 0x7F
        private const val ACK: Byte = 0x79
        private const val NACK: Byte = 0x1F
        private const val GET = 0x00
        private const val GET_ID = 0x02
        private const val READ = 0x11
        private const val GO = 0x21
        private const val WRITE = 0x31
        private const val ERASE = 0x43
        private const val ERASE_EXTENDED = 0x44
        private const val BLOCK = 256
        private const val WRITE_SHARE = 0.6f
        private const val SYNC_TIMEOUT_MS = 500
        private const val TIMEOUT_MS = 2000
        private const val ERASE_ALL_TIMEOUT_MS = 60_000

        private const val K = 1024
        private val F2_F4 = listOf(16 * K, 16 * K, 16 * K, 16 * K, 64 * K, 128 * K)
        private val F7 = listOf(32 * K, 32 * K, 32 * K, 32 * K, 128 * K, 256 * K)

        /** The sizes of the pages by ST's product ID, the last one going on, or null for a chip that is not known. */
        fun pageSizes(chip: Int): List<Int>? = when (chip) {
            0x457, 0x425, 0x417, 0x447 -> listOf(128) // L0
            0x416, 0x429, 0x427, 0x436, 0x437 -> listOf(256) // L1
            0x440, 0x444, 0x445, 0x412, 0x410, 0x420 -> listOf(K) // small F0 and F1
            0x442, 0x448, 0x414, 0x428, 0x418, 0x430, // F0 and F1
            0x432, 0x422, 0x439, 0x438, 0x446, // F3
            0x435, 0x462, 0x415, 0x461, 0x464, // L4
            0x460, 0x466, 0x456, 0x467, 0x468, 0x469, 0x479, // G0 and G4
            -> listOf(2 * K)
            0x411, 0x413, 0x419, 0x423, 0x433, 0x458, 0x431, 0x441, 0x421, 0x434, 0x463, 0x452 -> F2_F4
            0x449, 0x451 -> F7
            0x450 -> listOf(128 * K) // H74x and H75x
            else -> null
        }

        /** The numbers of the pages that [size] bytes at [offset] touch. */
        fun pages(sizes: List<Int>, offset: Int, size: Int): IntRange {
            var at = 0
            var page = 0
            var first = -1
            while (true) {
                val next = at + sizes[minOf(page, sizes.lastIndex)]
                if (first < 0 && offset < next) {
                    if (at != offset) throw UploadException("The sketch does not begin where a page of flash does")
                    first = page
                }
                if (offset + size <= next) return first..page
                at = next
                page++
            }
        }
    }
}
