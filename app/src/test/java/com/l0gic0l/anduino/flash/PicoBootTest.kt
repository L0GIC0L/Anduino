package com.l0gic0l.anduino.flash

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The boot loader of the RP2040 or RP2350, as the datasheets describe it. */
private class FakePico(override val rp2350: Boolean = false, private val refuse: Int? = null) : PicoTransport {
    val flash = HashMap<Long, ByteArray>()
    val commands = mutableListOf<Int>()
    var restarted = false
    private var exclusive = false
    private var xip = true
    private var status = 0
    private var expects = 0
    private var address = 0L
    private var pending = false

    override fun write(data: ByteArray, timeoutMs: Int) {
        if (expects > 0) {
            assertEquals(expects, data.size)
            expects = 0
            assertEquals("flash is erased first", null, flash[address])
            flash[address] = data
            return
        }
        assertEquals(32, data.size)
        val packet = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(0x431FD10B, packet.getInt(0))
        assertEquals("each command has a token of its own", commands.size + 1, packet.getInt(4))
        val id = packet.get(8).toInt()
        commands += id
        if (id == refuse) {
            status = 10
            throw IOException("stalled")
        }
        val size = packet.get(9).toInt()
        val a = packet.getInt(16).toLong() and 0xFFFFFFFFL
        when (id) {
            0x1 -> { assertEquals(1, size); exclusive = true }
            0x6 -> { assertEquals(0, size); xip = false }
            0x3 -> { check8(size, a); assertEquals(4096, packet.getInt(20)); flash.remove(a) }
            0x5 -> { check8(size, a); assertEquals(packet.getInt(20), packet.getInt(12)); expects = packet.getInt(12); address = a }
            0x2 -> { assertEquals(12, size); assertTrue(!rp2350); assertEquals(0L, a); assertEquals(500, packet.getInt(24)); restarted = true }
            0xA -> { assertEquals(16, size); assertTrue(rp2350); assertEquals(0L, a); assertEquals(500, packet.getInt(20)); restarted = true }
            else -> error("command $id")
        }
        pending = true
    }

    private fun check8(size: Int, a: Long) {
        assertEquals(8, size)
        assertTrue(exclusive && !xip && a % 4096 == 0L)
    }

    override fun awaitEnd(timeoutMs: Int) {
        assertTrue(pending && expects == 0)
        pending = false
    }

    override fun status() = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN).putInt(4, status).array()
    override fun reset() {}
}

class PicoBootTest {
    private fun block(address: Long, data: ByteArray, family: Long = Uf2.RP2040, flags: Int = 0x2000) =
        ByteBuffer.allocate(512).order(ByteOrder.LITTLE_ENDIAN).putInt(0x0A324655).putInt(0x9E5D5157.toInt()).putInt(flags).putInt(address.toInt())
            .putInt(data.size).putInt(0).putInt(1).putInt(family.toInt()).put(data).putInt(508, 0x0AB16F30).array()

    private fun page(value: Int) = ByteArray(256) { value.toByte() }

    @Test
    fun readsAUf2File() {
        val file = block(0x10FFFF00, page(0xEF), family = 0xE48BFF57) + block(0x10000F00, page(1)) + block(0x10001000, page(2)) +
            block(0x10003100, page(3)) + block(0x20000000, page(4), flags = 0x2001)
        val uf2 = Uf2.parse(file)
        assertEquals(listOf(0x10000000L, 0x10001000L, 0x10003000L), uf2.sectors.keys.toList())
        assertEquals(Uf2.RP2040, uf2.family)
        val first = uf2.sectors.getValue(0x10000000)
        assertEquals(listOf(0xFF, 0xFF, 1, 1), listOf(0, 0xEFF, 0xF00, 0xFFF).map { first[it].toInt() and 0xFF })
        assertThrows(UploadException::class.java) { Uf2.parse(ByteArray(512)) }
        assertThrows(UploadException::class.java) { Uf2.parse(file.copyOf(700)) }
    }

    @Test
    fun uploadsToBothChips() {
        for (newer in listOf(false, true)) {
            val family = if (newer) Uf2.RP2350_ARM else Uf2.RP2040
            val image = Uf2.parse((0 until 40).map { block(0x10000000L + it * 256, page(it), family) }.reduce(ByteArray::plus))
            val board = FakePico(newer)
            board.flash[0x10001000] = ByteArray(4096)
            val progress = mutableListOf<Float>()
            PicoBoot(board).upload(image, progress::add)
            assertEquals(listOf(0x1, 0x6, 3, 5, 3, 5, 3, 5, if (newer) 0xA else 0x2), board.commands)
            assertTrue(board.restarted)
            image.sectors.forEach { (at, data) -> assertArrayEquals(data, board.flash[at]) }
            assertEquals(1f, progress.last(), 0f)
        }
    }

    @Test
    fun saysWhyItFailed() {
        val image = Uf2.parse(block(0x10000000, page(1)))
        val wrongChip = assertThrows(UploadException::class.java) { PicoBoot(FakePico(rp2350 = true)).upload(image) {} }
        assertTrue(wrongChip.message!!.contains("RP2350"))
        val refused = assertThrows(UploadException::class.java) { PicoBoot(FakePico(refuse = 3)).upload(image) {} }
        assertEquals("The boot loader refused to erase flash (not permitted)", refused.message)
        val ram = Uf2.parse(block(0x20000000, page(1)))
        assertThrows(UploadException::class.java) { PicoBoot(FakePico()).upload(ram) {} }
        val board = FakePico()
        assertThrows(UploadCancelledException::class.java) { PicoBoot(board) { throw UploadCancelledException() }.upload(image) {} }
        assertTrue(board.flash.isEmpty())
    }
}
