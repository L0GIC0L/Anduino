package com.l0gic0l.anduino.flash

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.util.zip.CRC32

private fun crc(data: ByteArray) = "%08x".format(CRC32().apply { update(data) }.value)
private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }
private fun trace(name: String) = File("src/test/resources/stm32/$name.txt").readLines()

/** The ROM boot loader after AN3155. What is not erased cannot be written. */
private class FakeStm32(
    private val chip: Int,
    private val extended: Boolean,
    private val silentFor: Int = 0,
    private val isProtected: Boolean = false,
    private val broken: Boolean = false,
    private var synced: Boolean = false,
) : SerialTransport {
    override val usbVendorId: Int? = 0x1A86
    override val usbProductId: Int? = 0x7523
    val flash = ByteArray(1024 * 1024) { 0x55 }
    val changes = mutableListOf<String>()
    private var tries = 0
    private val input = ArrayDeque<Byte>()
    private val output = ArrayDeque<Byte>()
    private var next: (() -> Boolean)? = null

    private fun send(vararg b: Int) = output.addAll(b.map { it.toByte() })

    /** Runs [then] once [size] bytes are there; they have to add up to zero. */
    private fun await(size: (ArrayDeque<Byte>) -> Int, checked: Boolean = true, then: (ByteArray) -> Unit) {
        next = {
            val n = if (input.isEmpty()) Int.MAX_VALUE else size(input)
            if (input.size < n) false else {
                next = null
                val data = ByteArray(n) { input.removeFirst() }
                if (checked) assertEquals("checksum", 0, data.fold(0) { x, b -> x xor b.toInt() } and 0xFF)
                then(data)
                true
            }
        }
    }

    private fun address(then: (Int) -> Unit) = await({ 5 }) { a ->
        send(0x79)
        then(a.take(4).fold(0) { x, b -> (x shl 8) or (b.toInt() and 0xFF) })
    }

    private fun erase(numbers: List<Int>) {
        var at = 0
        var page = 0
        val sizes = Stm32Serial.pageSizes(chip)!!
        while (at < flash.size) {
            val end = at + sizes[minOf(page, sizes.lastIndex)]
            if (page++ in numbers) flash.fill(-1, at, minOf(end, flash.size))
            at = end
        }
    }

    override fun write(data: ByteArray) {
        if (!synced) {
            if (data.contentEquals(byteArrayOf(0x7F)) && ++tries > silentFor) { synced = true; send(0x79) }
            return
        }
        input.addAll(data.toList())
        while (true) {
            next?.let { if (it()) return@let else return }
            if (next != null) continue
            if (input.size < 2) { if (input.singleOrNull() == 0x7F.toByte()) { input.clear(); send(0x1F) }; return }
            val command = input.removeFirst().toInt()
            assertEquals(command.inv(), input.removeFirst().toInt())
            if (isProtected && command in listOf(0x11, 0x21, 0x31, 0x43, 0x44)) { send(0x1F); continue }
            send(0x79)
            when (command) {
                0x00 -> send(11, 0x31, 0x00, 0x01, 0x02, 0x11, 0x21, 0x31, if (extended) 0x44 else 0x43, 0x63, 0x73, 0x82, 0x92, 0x79)
                0x02 -> send(1, chip shr 8, chip and 0xFF, 0x79)
                0x21 -> address { changes += "go %08x".format(it) }
                0x11 -> address { at ->
                    await({ 2 }, checked = false) { n ->
                        send(0x79)
                        val size = (n[0].toInt() and 0xFF) + 1
                        output.addAll(flash.copyOfRange(at - BASE, at - BASE + size).toList())
                    }
                }
                0x31 -> address { at ->
                    await({ (it.first().toInt() and 0xFF) + 3 }) { all ->
                        val block = all.copyOfRange(1, all.size - 1)
                        changes += "write %08x %d %s".format(at, block.size, crc(block))
                        block.forEachIndexed { i, b -> flash[at - BASE + i] = (flash[at - BASE + i].toInt() and b.toInt()).toByte() }
                        if (broken) flash[at - BASE + 3] = 0
                        send(0x79)
                    }
                }
                0x43 -> await({ if (it.first().toInt() == -1) 2 else (it.first().toInt() and 0xFF) + 3 }, checked = false) { all ->
                    changes += "erase " + all.hex()
                    if (all[0].toInt() == -1) flash.fill(-1) else erase(all.drop(1).dropLast(1).map { it.toInt() and 0xFF })
                    send(0x79)
                }
                0x44 -> await({
                    if (it.size < 2) Int.MAX_VALUE else {
                        val n = ((it[0].toInt() and 0xFF) shl 8) or (it[1].toInt() and 0xFF)
                        if (n == 0xFFFF) 3 else 2 * (n + 1) + 3
                    }
                }) { all ->
                    changes += "eerase " + all.hex()
                    if (all[0].toInt() == -1) flash.fill(-1)
                    else erase(all.drop(2).dropLast(1).chunked(2).map { (h, l) -> ((h.toInt() and 0xFF) shl 8) or (l.toInt() and 0xFF) })
                    send(0x79)
                }
            }
        }
    }

    override fun read(buf: ByteArray, timeoutMs: Int): Int {
        if (output.isEmpty()) Thread.sleep(minOf(timeoutMs, 20).toLong())
        var n = 0
        while (n < minOf(buf.size, 64) && output.isNotEmpty()) buf[n++] = output.removeFirst()
        return n
    }

    override fun setDtr(value: Boolean) {}
    override fun setRts(value: Boolean) {}
    override fun setBaudRate(baud: Int) {}
    override fun purgeInput() = output.clear()

    private companion object { const val BASE = 0x08000000 }
}

/** An STM32F4 in DFU mode after AN3156, where the work begins with the first look at the state. */
private class FakeDfu(private val isProtected: Boolean = false, private val broken: Boolean = false, private var state: Int = 2) : DfuTransport {
    override val layout = "@Internal Flash  /0x08000000/04*016Kg,01*064Kg,07*128Kg"
    override val transferSize = 2048
    val flash = ByteArray(1024 * 1024) { 0x55 }
    val changes = mutableListOf<String>()
    private var address = 0
    private var status = 0
    var gone = false

    override fun send(request: Int, value: Int, data: ByteArray) {
        if (state == 10 && request != DfuSe.CLEAR_STATUS) throw IOException("stall")
        when (request) {
            DfuSe.CLEAR_STATUS, DfuSe.ABORT -> { state = 2; status = 0 }
            DfuSe.DOWNLOAD -> {
                assertTrue("state $state", state == 2 || state == 5)
                changes += if (value == 0) "0 " + data.hex() else "$value ${data.size} ${crc(data)}"
                state = 3
                when {
                    data.isEmpty() -> state = 6
                    value == 0 -> {
                        val at = data.drop(1).reversed().fold(0) { x, b -> (x shl 8) or (b.toInt() and 0xFF) }
                        if (data[0].toInt() == 0x21) address = at
                        else if (isProtected) status = 11
                        else DfuSe.sectors(layout).single { at >= it.address && at < it.address + it.size }
                            .let { flash.fill(-1, (it.address - BASE).toInt(), (it.address - BASE).toInt() + it.size) }
                    }
                    else -> data.forEachIndexed { i, b ->
                        val at = address - BASE + (value - 2) * transferSize + i
                        flash[at] = (flash[at].toInt() and b.toInt()).toByte()
                        if (broken) flash[at] = 0
                    }
                }
            }
        }
    }

    override fun receive(request: Int, value: Int, size: Int): ByteArray {
        if (request == DfuSe.UPLOAD) {
            assertTrue("state $state", state == 2 || state == 9)
            state = 9
            val at = address - BASE + (value - 2) * transferSize
            return flash.copyOfRange(at, at + size)
        }
        if (state == 6) { gone = true; throw IOException("gone") }
        if (status != 0) state = 10 else if (state == 3) state = 4 else if (state == 4) state = 5
        return byteArrayOf(status.toByte(), if (state == 4) 7 else 0, 0, 0, state.toByte(), 0)
    }

    private companion object { const val BASE = 0x08000000 }
}

class Stm32Test {
    private val image = File("src/test/resources/bossac/image.bin").readBytes()

    /** The same commands as stm32flash 0.7 sent to a simulated chip; only the last block is filled up further here. */
    private fun serial(chip: Int, extended: Boolean, trace: String, offset: Int = 0, board: FakeStm32 = FakeStm32(chip, extended)) {
        var last = 0f
        Stm32Serial(board).upload(image, offset, Stm32Serial.FLASH + offset) { assertTrue(it > last); last = it }
        assertEquals(1f, last, 0.001f)
        fun List<String>.same() = filterIndexed { i, _ -> i != lastIndex - 1 }
        assertEquals(trace(trace).same(), board.changes.same())
        assertEquals(trace(trace).size, board.changes.size)
        assertArrayEquals(image, board.flash.copyOfRange(offset, offset + image.size))
        assertTrue("what is in front of the sketch stays", board.flash.take(offset).all { it == 0x55.toByte() })
        assertEquals("what is behind it too", 0x55, board.flash.last().toInt())
    }

    @Test fun uploadsToAnF1AsStm32flash() = serial(0x410, false, "f1")

    @Test fun keepsABootLoaderInFrontOfTheSketch() {
        serial(0x410, false, "f1-offset", 0x800)
        serial(0x413, true, "f4-offset", 0x4000)
    }

    @Test fun uploadsToAnF4AsStm32flash() = serial(0x413, true, "f4")

    @Test fun uploadsToAnL0WithItsSmallPages() = serial(0x417, true, "l0")

    @Test fun waitsForTheBootLoader() = serial(0x410, false, "f1", board = FakeStm32(0x410, false, silentFor = 2))

    @Test fun goesOnWithABootLoaderThatIsInStep() = serial(0x410, false, "f1", board = FakeStm32(0x410, false, synced = true))

    @Test
    fun erasesAChipThatIsNotKnownAsAWhole() {
        val board = FakeStm32(0x999, true)
        Stm32Serial(board).upload(image, 0, Stm32Serial.FLASH) {}
        assertEquals("eerase ffff00", board.changes.first())
        assertArrayEquals(image, board.flash.copyOf(image.size))
        val other = FakeStm32(0x999, true)
        assertThrows(UploadException::class.java) { Stm32Serial(other).upload(image, 0x800, Stm32Serial.FLASH) {} }
        assertEquals(emptyList<String>(), other.changes)
    }

    @Test
    fun saysWhatIsWrongOverSerial() {
        fun message(board: FakeStm32) =
            assertThrows(UploadException::class.java) { Stm32Serial(board, connectTimeoutMs = 600).upload(image, 0, Stm32Serial.FLASH) {} }.message!!
        assertTrue("does not answer" in message(FakeStm32(0x410, false, silentFor = 100)))
        assertTrue("protected" in message(FakeStm32(0x410, false, isProtected = true)))
        assertTrue("Verification failed at 0x08000000" in message(FakeStm32(0x410, false, broken = true)))
        assertThrows(UploadException::class.java) { Stm32Serial.pages(listOf(1024), 0x10, 5) }
    }

    private fun dfu(data: ByteArray, offset: Int, trace: String, board: FakeDfu = FakeDfu()) {
        var last = 0f
        DfuSe(board, sleep = {}).upload(data, Stm32Serial.FLASH + offset, Stm32Serial.FLASH + offset) { assertTrue(it > last); last = it }
        assertEquals(1f, last, 0.001f)
        // dfu-util erases and writes alike, but does not read back here.
        val leave = 2
        assertEquals(trace(trace).dropLast(leave), board.changes.dropLast(leave + 1))
        assertEquals(trace(trace).takeLast(leave), board.changes.takeLast(leave))
        assertArrayEquals(data, board.flash.copyOfRange(offset, offset + data.size))
        assertTrue(board.flash.take(offset).all { it == 0x55.toByte() })
        assertTrue("the sketch runs", board.gone)
    }

    @Test fun uploadsOverUsbAsDfuUtil() = dfu(image, 0, "dfu")

    @Test fun leavesAnErrorStateFirst() = dfu(image, 0, "dfu", FakeDfu(state = 10))

    @Test fun keepsABootLoaderOverUsb() {
        val board = FakeDfu()
        DfuSe(board, sleep = {}).upload(ByteArray(80_000) { it.toByte() }, 0x08004000, 0x08004000) {}
        assertTrue(board.flash.take(0x4000).all { it == 0x55.toByte() })
        assertEquals(trace("dfu-offset").filter { it.startsWith("0 41") }, board.changes.filter { it.startsWith("0 41") })
    }

    @Test
    fun saysWhatIsWrongOverUsb() {
        fun message(board: FakeDfu, size: Int = image.size, at: Long = 0x08000000) =
            assertThrows(UploadException::class.java) { DfuSe(board, sleep = {}).upload(ByteArray(size) { 1 }, at, at) {} }.message!!
        assertTrue("protected" in message(FakeDfu(isProtected = true)))
        assertTrue("Verification failed at 0x08000000" in message(FakeDfu(broken = true)))
        assertTrue("does not fit" in message(FakeDfu(), size = 1024 * 1024 + 1))
        assertTrue("does not begin" in message(FakeDfu(), at = 0x08000800))
    }

    @Test
    fun readsWhatTheBoardTellsAboutItself() {
        val sectors = DfuSe.sectors("@Internal Flash  /0x08000000/03*016Ka,01*016Kg,01*064Kg,07*128Kg,1*512 a/0x08200000/2*1Mg")
        assertEquals(15, sectors.size)
        assertEquals(listOf(false, false, false, true, true), sectors.take(5).map { it.writable })
        assertEquals(0x08020000L, sectors[5].address)
        assertEquals(DfuSe.Sector(0x08300000, 1024 * 1024, true), sectors.last())
        assertThrows(UploadException::class.java) { DfuSe.sectors("@Internal Flash  /0x08000000/what") }
        val raw = byteArrayOf(9, 2, 27, 0, 1, 1, 0, 0, 50, 9, 4, 0, 0, 0, -2, 1, 2, 4, 9, 0x21, 0x0B, -1, 0, 0, 8, 0x1A, 1)
        assertEquals(2048, DfuSe.transferSize(raw))
        assertEquals(1024, DfuSe.transferSize(raw.copyOf(18)))
        assertEquals(1024, DfuSe.transferSize(ByteArray(0)))
        assertNull(Stm32Serial.pageSizes(0x999))
    }
}
