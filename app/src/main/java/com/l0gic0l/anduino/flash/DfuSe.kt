package com.l0gic0l.anduino.flash

import java.io.IOException

/** The control transfers of a USB device in DFU mode. */
interface DfuTransport {
    /** How the flash is divided, as the name of its interface tells: `@Internal Flash  /0x08000000/04*016Kg,...`. */
    val layout: String

    /** How many bytes go into one transfer. */
    val transferSize: Int

    /** A request to the board, with [value] as the number of the block. */
    @Throws(IOException::class)
    fun send(request: Int, value: Int, data: ByteArray)

    /** A request that the board answers with [size] bytes. */
    @Throws(IOException::class)
    fun receive(request: Int, value: Int, size: Int): ByteArray
}

/**
 * Uploads to the boot loader in the ROM of an STM32 over USB, with ST's additions to USB DFU 1.1 (AN3156). Only the
 * sectors that the sketch needs are erased, in the order dfu-util does it.
 */
class DfuSe(
    private val transport: DfuTransport,
    private val log: (String) -> Unit = {},
    private val sleep: (Long) -> Unit = Thread::sleep,
    private val checkCancelled: () -> Unit = {},
) {
    /** Writes [image] to [address], checks it and starts it at [start]. */
    fun upload(image: ByteArray, address: Long, start: Long, progress: (Float) -> Unit) {
        val end = address + image.size
        val sectors = sectors(transport.layout).filter { it.address < end && it.address + it.size > address }
        if (sectors.sumOf { it.size.toLong() } < image.size || sectors.any { !it.writable }) throw UploadException("The sketch does not fit into the flash of this chip")
        if (sectors.first().address != address) throw UploadException("The sketch does not begin where a sector of flash does")
        idle()
        log("Erasing ${sectors.size} ${if (sectors.size == 1) "sector" else "sectors"}")
        sectors.forEachIndexed { i, sector ->
            checkCancelled()
            command(ERASE, sector.address, "erase flash")
            progress((i + 1) * ERASE_SHARE / sectors.size)
        }
        val size = transport.transferSize
        for (at in image.indices step size) {
            checkCancelled()
            val block = image.copyOfRange(at, minOf(at + size, image.size))
            command(SET_ADDRESS, address + at, "write at 0x%08X".format(address + at))
            download(FIRST_BLOCK, block, "write at 0x%08X".format(address + at))
            progress(ERASE_SHARE + (at + block.size) * WRITE_SHARE / image.size)
        }
        transport.send(ABORT, 0, NOTHING)
        command(SET_ADDRESS, address, "read flash")
        transport.send(ABORT, 0, NOTHING)
        for ((i, at) in (image.indices step size).withIndex()) {
            checkCancelled()
            val n = minOf(size, image.size - at)
            if (!transport.receive(UPLOAD, FIRST_BLOCK + i, n).contentEquals(image.copyOfRange(at, at + n))) {
                throw UploadException("Verification failed at 0x%08X".format(address + at))
            }
            progress(ERASE_SHARE + WRITE_SHARE + (at + n) * (1 - ERASE_SHARE - WRITE_SHARE) / image.size)
        }
        transport.send(ABORT, 0, NOTHING)
        command(SET_ADDRESS, start, "start the sketch")
        // An empty block and a look at the state leave the boot loader. The board may be gone before it answers.
        transport.send(DOWNLOAD, FIRST_BLOCK, NOTHING)
        runCatching { status() }
    }

    private fun idle() {
        repeat(4) {
            when (status().state) {
                IDLE -> return
                ERROR -> transport.send(CLEAR_STATUS, 0, NOTHING)
                else -> transport.send(ABORT, 0, NOTHING)
            }
        }
        throw UploadException("The boot loader is busy. Press RESET with BOOT0 at 1 and retry.")
    }

    private fun command(id: Int, address: Long, what: String) =
        download(0, byteArrayOf(id.toByte()) + ByteArray(4) { (address shr (8 * it)).toByte() }, what)

    /** The board starts its work when it is asked for its state, and says how long to wait until the next time. */
    private fun download(block: Int, data: ByteArray, what: String) {
        transport.send(DOWNLOAD, block, data)
        val deadline = System.nanoTime() + BUSY_TIMEOUT_MS * 1_000_000L
        while (true) {
            val now = status()
            if (now.state == ERROR || now.status != 0) {
                runCatching { transport.send(CLEAR_STATUS, 0, NOTHING) }
                throw UploadException("The boot loader refused to $what. " + (REASONS[now.status] ?: "Error ${now.status}."))
            }
            if (now.state == DOWNLOAD_IDLE) return
            if (System.nanoTime() > deadline) throw UploadException("The boot loader took too long to $what")
            sleep(now.waitMs.coerceAtMost(5000))
        }
    }

    private class Status(val status: Int, val waitMs: Long, val state: Int)

    private fun status(): Status {
        val answer = transport.receive(GET_STATUS, 0, 6).map { it.toInt() and 0xFF }
        if (answer.size < 6) throw UploadException("The boot loader stopped answering")
        return Status(answer[0], (answer[1] or (answer[2] shl 8) or (answer[3] shl 16)).toLong(), answer[4])
    }

    data class Sector(val address: Long, val size: Int, val writable: Boolean)

    companion object {
        const val VENDOR = 0x0483
        const val PRODUCT = 0xDF11

        const val DOWNLOAD = 1
        const val UPLOAD = 2
        const val GET_STATUS = 3
        const val CLEAR_STATUS = 4
        const val ABORT = 6

        private const val SET_ADDRESS = 0x21
        private const val ERASE = 0x41
        private const val FIRST_BLOCK = 2
        private const val IDLE = 2
        private const val DOWNLOAD_IDLE = 5
        private const val ERROR = 10
        private const val BUSY_TIMEOUT_MS = 60_000L
        private const val ERASE_SHARE = 0.2f
        private const val WRITE_SHARE = 0.6f
        private val NOTHING = ByteArray(0)
        private val REASONS = mapOf(
            3 to "Writing failed.", 4 to "Erasing failed.", 5 to "The flash was not empty.", 8 to "The address is outside of the flash.",
            11 to "The flash is protected against reading or writing.",
        )

        fun isBootLoader(vendor: Int, product: Int) = vendor == VENDOR && product == PRODUCT

        /** The transfer size from the DFU functional descriptor among all [descriptors], or the 1024 bytes that every chip takes. */
        fun transferSize(descriptors: ByteArray): Int {
            var at = 0
            while (at + 1 < descriptors.size) {
                val length = descriptors[at].toInt() and 0xFF
                if (length < 2) break
                if (descriptors[at + 1].toInt() == 0x21 && length >= 7 && at + 7 <= descriptors.size) {
                    return ((descriptors[at + 5].toInt() and 0xFF) or ((descriptors[at + 6].toInt() and 0xFF) shl 8)).takeIf { it > 0 } ?: 1024
                }
                at += length
            }
            return 1024
        }

        /** Reads `@name/0x08000000/04*016Kg,01*064Kg/0x...`. The last letter says what can be done with the sectors. */
        fun sectors(layout: String): List<Sector> {
            val parts = layout.split('/').drop(1)
            return parts.chunked(2).filter { it.size == 2 }.flatMap { (start, groups) ->
                var at = start.trim().removePrefix("0x").toLongOrNull(16) ?: throw UploadException("Unknown layout of the flash: $layout")
                groups.split(',').flatMap { group ->
                    val (count, size, unit, kind) = GROUP.matchEntire(group.trim())?.destructured ?: throw UploadException("Unknown layout of the flash: $layout")
                    val bytes = size.toInt() * when (unit) { "K" -> 1024; "M" -> 1024 * 1024; else -> 1 }
                    // Bits: 1 readable, 2 erasable, 4 writable.
                    List(count.toInt()) { Sector(at, bytes, (kind[0].code and 6) == 6).also { at += bytes } }
                }
            }
        }

        private val GROUP = Regex("""(\d+)\*(\d+)([ BKM]?)([a-g])""")
    }
}
