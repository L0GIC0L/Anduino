package com.l0gic0l.anduino.flash

import java.io.IOException

/**
 * Uploader for boards with a SAMD21 or SAMD51 and Arduino's boot loader: Zero, MKR, Nano 33 IoT, and those of Adafruit
 * and Seeed. It speaks SAM-BA with Arduino's additions, as bossac does: X erases, Y writes a buffer, Z gives a checksum.
 */
class SamBa(
    private val port: SerialTransport,
    private val log: (String) -> Unit = {},
    private val checkCancelled: () -> Unit = {},
) {
    private class Chip(val name: String, val flash: Int, val page: Int, val bootLoader: Int, val m4: Boolean)

    private var reader = ByteReader(port)

    /**
     * Writes [image] to [offset], where the board's core places sketches. With [eraseAll] everything from there on is
     * erased first, and otherwise only what the image needs.
     */
    fun upload(image: ByteArray, offset: Int, eraseAll: Boolean, onProgress: (Float) -> Unit) {
        port.setDtr(true)
        port.purgeInput()
        val version = connect()
        log("Connected to boot loader \"$version\".")
        val additions = Regex("""\[Arduino:(\w+)]""").find(version)?.groupValues?.get(1).orEmpty()
        if ("XYZ".any { it !in additions }) throw UploadException("This boot loader has no Arduino additions, which the upload needs")
        val chip = identify()
        log("Chip: ${chip.name}, ${chip.flash / 1024} KB of flash.")
        if (offset < chip.bootLoader) throw UploadException("An upload to 0x%x would overwrite the boot loader".format(offset))
        if (offset % BLOCK != 0) throw UploadException("An upload can't start at 0x%x".format(offset))
        if (offset + image.size > chip.flash) throw UploadException("The sketch is too big: ${image.size} bytes, and there is room for ${chip.flash - offset}")

        // Until the erase begins the old sketch is whole, so this is the last moment to cancel without a loss.
        checkCancelled()
        if (eraseAll) {
            send("X%08X".format(offset))
            expect("X", ERASE_MS, "erase the flash")
        }
        val pages = image.copyOf((image.size + chip.page - 1) / chip.page * chip.page)
        val blocks = (pages.size + BLOCK - 1) / BLOCK
        fun block(i: Int) = pages.copyOfRange(i * BLOCK, minOf((i + 1) * BLOCK, pages.size))
        for (i in 0 until blocks) {
            checkCancelled()
            val data = block(i)
            val address = offset + i * BLOCK
            send("S%08X,%08X".format(BUFFER, data.size))
            port.write(data)
            if (!eraseAll) if (chip.m4) eraseBlock(address) else eraseRows(address, data.size)
            send("Y%08X,0".format(BUFFER))
            expect("Y", ANSWER_MS, "take the data")
            send("Y%08X,%08X".format(address, data.size))
            expect("Y", ERASE_MS, "write at 0x%x".format(address))
            onProgress((i + 1f) / (blocks * 2))
        }
        for (i in 0 until blocks) {
            checkCancelled()
            val data = block(i)
            val address = offset + i * BLOCK
            if (checksum(address, data.size) != crc16(data) && !read(address, data.size).contentEquals(data)) {
                throw UploadException("Verification failed at 0x%x".format(address))
            }
            onProgress((blocks + i + 1f) / (blocks * 2))
        }
        // Restarts the processor, which begins the sketch. The board leaves the bus with it.
        try {
            writeWord(0xE000ED0CL, 0x05FA0004)
        } catch (_: IOException) {
        }
        log("${image.size} bytes written and verified.")
    }

    private fun connect(): String {
        var last: IOException? = null
        repeat(5) {
            checkCancelled()
            try {
                send("N")
                reader.exactly(2, 500)
                send("V")
                val line = StringBuilder()
                while (!line.endsWith("\n\r")) line.append(reader.exactly(1, 500)[0].toInt().toChar())
                return line.toString().trim()
            } catch (e: IOException) {
                last = e
                port.purgeInput()
                reader = ByteReader(port)
            }
        }
        throw UploadException("Boot loader not responding. Double-tap RESET and upload again.", last)
    }

    private fun identify(): Chip {
        val core = readWord(0xE000ED00L) and 0xFFF0
        val id = if (core == 0xC600L || core == 0xC240L) readWord(0x41002018L) else 0
        return CHIPS[id and 0xFFFF00FFL] ?: throw UploadException("Can't upload to this chip yet (id 0x%08x)".format(id))
    }

    /** Erases the rows of four pages that [size] bytes from [address] touch (SAMD21). */
    private fun eraseRows(address: Int, size: Int) {
        for (row in address until address + size step ROW) {
            await("erase at 0x%x".format(row)) { readWord(NVM + 0x14) and 1L != 0L }
            writeWord(NVM + 0x18, readWord(NVM + 0x18) or 0xFFEB) // forget earlier errors
            writeWord(NVM + 0x1C, row / 2L)
            writeWord(NVM, 0xA502)
            await("erase at 0x%x".format(row)) { readWord(NVM + 0x14) and 1L != 0L }
            if (readWord(NVM + 0x14) and 2L != 0L) throw UploadException("The chip refused to erase at 0x%x".format(row))
        }
    }

    /** Erases the block of 8 KB that begins at [address], if one does (SAMD51). */
    private fun eraseBlock(address: Int) {
        if (address % ERASE_BLOCK != 0) return
        val what = "erase at 0x%x".format(address)
        writeWord(NVM + 0x14, address.toLong())
        await(what) { readByte(NVM + 0x12) and 1 != 0 }
        writeWord(NVM + 0x04, 0xA501)
        await(what) { readByte(NVM + 0x12) and 1 != 0 }
        if (readByte(NVM + 0x10) and 0xCE != 0) throw UploadException("The chip refused to $what")
    }

    private fun await(what: String, done: () -> Boolean) {
        val end = System.currentTimeMillis() + ANSWER_MS
        while (!done()) if (System.currentTimeMillis() > end) throw UploadException("The chip took too long to $what")
    }

    /** Arduino's boot loaders spoil answers of 64 bytes and more over USB. */
    private fun read(address: Int, size: Int): ByteArray {
        val out = ByteArray(size)
        for (at in 0 until size step MOST_READ) {
            val n = minOf(MOST_READ, size - at)
            send("R%08X,%08X".format(address + at, n))
            reader.exactly(n, ANSWER_MS).copyInto(out, at)
        }
        return out
    }

    private fun checksum(address: Int, size: Int): Int {
        send("Z%08X,%08X".format(address, size))
        val answer = String(reader.exactly(12, ERASE_MS), Charsets.US_ASCII) // Z00001234#\n\r
        return answer.takeIf { it[0] == 'Z' }?.substring(1, 9)?.toLongOrNull(16)?.toInt() ?: throw IOException("Unexpected answer \"${answer.trim()}\"")
    }

    private fun readWord(address: Long): Long {
        send("w%08X,4".format(address))
        return reader.exactly(4, ANSWER_MS).foldIndexed(0L) { i, sum, b -> sum or ((b.toLong() and 0xFF) shl (8 * i)) }
    }

    private fun readByte(address: Long): Int {
        send("o%08X,4".format(address))
        return reader.exactly(1, ANSWER_MS)[0].toInt() and 0xFF
    }

    private fun writeWord(address: Long, value: Long) = send("W%08X,%08X".format(address, value))

    private fun expect(letter: String, timeoutMs: Int, what: String) {
        val answer = String(reader.exactly(3, timeoutMs), Charsets.US_ASCII)
        if (!answer.startsWith(letter)) throw UploadException("The boot loader refused to $what (answer \"${answer.trim()}\")")
    }

    /** Each command goes out by itself: the boot loader loses data that comes in one USB packet with a command. */
    private fun send(command: String) = port.write("$command#".toByteArray(Charsets.US_ASCII))

    companion object {
        private const val BLOCK = 4096
        private const val ROW = 256
        private const val ERASE_BLOCK = 8192
        private const val MOST_READ = 63
        private const val ANSWER_MS = 2_000
        private const val ERASE_MS = 20_000
        /** In RAM, above what the boot loader uses itself; where bossac puts its buffer. */
        private const val BUFFER = 0x20004034
        private const val NVM = 0x41004000L

        /** By device id without the revision, as in bossac. All have 32 KB of RAM or more. */
        private val CHIPS: Map<Long, Chip> = buildMap {
            fun d21(name: String, vararg ids: Long) = ids.forEach { put(it, Chip(name, 256 * 1024, 64, 0x2000, m4 = false)) }
            fun m4(name: String, kb: Int, vararg ids: Long) = ids.forEach { put(it, Chip(name, kb * 1024, 512, 0x4000, m4 = true)) }
            d21("SAMD21", 0x10010000, 0x10010005, 0x1001000A, 0x1001000F)
            d21("SAMR21", 0x10010018, 0x10010019, 0x1001001C)
            m4("SAMD51", 256, 0x60060006, 0x60060008)
            m4("SAMD51", 512, 0x60060001, 0x60060003, 0x60060005, 0x60060007)
            m4("SAMD51", 1024, 0x60060000, 0x60060002, 0x60060004)
            m4("SAME51", 256, 0x61810003)
            m4("SAME51", 512, 0x61810001, 0x61810002)
            m4("SAME51", 1024, 0x61810000, 0x61810004)
            m4("SAME53", 256, 0x61830006)
            m4("SAME53", 512, 0x61830003, 0x61830005)
            m4("SAME53", 1024, 0x61830002, 0x61830004)
            m4("SAME54", 512, 0x61840001, 0x61840003)
            m4("SAME54", 1024, 0x61840000, 0x61840002)
        }

        fun crc16(data: ByteArray): Int = data.fold(0) { crc, b ->
            (0 until 8).fold(crc xor ((b.toInt() and 0xFF) shl 8)) { c, _ -> if (c and 0x8000 != 0) (c shl 1) xor 0x1021 else c shl 1 } and 0xFFFF
        }
    }
}

/** Where a sketch goes and how much is erased for it, from the board's build properties. */
data class SamBaPlan(val offset: Int, val eraseAll: Boolean) {
    companion object {
        fun of(props: Map<String, String>): SamBaPlan {
            val tool = BuildProperties.uploadTool(props).orEmpty()
            val pattern = FlashPlanParser.tokenize(props["tools.$tool.upload.pattern"].orEmpty())
            val given = pattern.firstOrNull { it.startsWith("--offset=") }?.substringAfter('=')?.takeIf(FlashPlanParser::isAddress) ?: props["upload.offset"]
            val usual = if (props["build.mcu"] == "cortex-m4") 0x4000 else 0x2000
            return SamBaPlan(given?.let { FlashPlanParser.parseAddress(it).toInt() } ?: usual, pattern.isEmpty() || "-e" in pattern)
        }
    }
}
