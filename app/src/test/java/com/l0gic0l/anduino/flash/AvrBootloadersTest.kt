package com.l0gic0l.anduino.flash

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private abstract class FakeBoard(size: Int) : SerialTransport {
    override val usbVendorId: Int? = 0x2341
    override val usbProductId: Int? = null
    val flash = ByteArray(size) { 0xFF.toByte() }
    protected val input = ArrayDeque<Byte>()
    protected val output = ArrayDeque<Byte>()
    var left = false

    override fun read(buf: ByteArray, timeoutMs: Int): Int {
        // As full-speed USB does, at most 64 bytes at a time.
        var n = 0
        while (n < minOf(buf.size, 64) && output.isNotEmpty()) buf[n++] = output.removeFirst()
        return n
    }

    override fun write(data: ByteArray) {
        input.addAll(data.toList())
        process()
    }

    protected fun take(n: Int) = ByteArray(n) { input.removeFirst() }
    protected fun send(vararg data: Byte) = output.addAll(data.toList())
    abstract fun process()
    override fun setDtr(value: Boolean) {}
    override fun setRts(value: Boolean) {}
    override fun setBaudRate(baud: Int) {}
    override fun purgeInput() = output.clear()
}

private fun u(b: Byte) = b.toInt() and 0xFF

/** After the Mega's stk500boot.c. */
private class FakeMega(private val broken: Boolean = false) : FakeBoard(256 * 1024) {
    private var address = 0

    override fun process() {
        while (input.size >= 6) {
            val size = (u(input[2]) shl 8) or u(input[3])
            if (input.size < size + 6) return
            val message = take(size + 6)
            assertEquals(0x1B, u(message[0]))
            assertEquals(0x0E, u(message[4]))
            assertEquals(0.toByte(), Stk500v2.xor(message))
            val body = message.copyOfRange(5, 5 + size)
            val ok = byteArrayOf(body[0], 0)
            val answer = when (body[0]) {
                Stk500v2.CMD_SIGN_ON -> ok + 8.toByte() + "AVRISP_2".toByteArray()
                Stk500v2.CMD_READ_SIGNATURE_ISP -> ok + byteArrayOf(0x1E, 0x98.toByte(), 0x01)[body[4].toInt()] + 0.toByte()
                Stk500v2.CMD_LOAD_ADDRESS -> {
                    address = ((u(body[1]) shl 24) or (u(body[2]) shl 16) or (u(body[3]) shl 8) or u(body[4])) shl 1
                    ok
                }
                Stk500v2.CMD_PROGRAM_FLASH_ISP -> {
                    val n = (u(body[1]) shl 8) or u(body[2])
                    assertEquals(n + 10, body.size)
                    body.copyInto(flash, address, 10)
                    if (broken) flash[address] = 0
                    ok
                }
                Stk500v2.CMD_READ_FLASH_ISP -> ok + flash.copyOfRange(address, address + ((u(body[1]) shl 8) or u(body[2]))) + 0.toByte()
                Stk500v2.CMD_LEAVE_PROGMODE_ISP -> ok.also { left = true }
                Stk500v2.CMD_ENTER_PROGMODE_ISP -> ok
                else -> byteArrayOf(body[0], 0xC0.toByte())
            }
            val reply = byteArrayOf(0x1B, message[1], (answer.size shr 8).toByte(), answer.size.toByte(), 0x0E) + answer
            // Left over from the sketch.
            send(0x41, 0x0A)
            send(*reply, Stk500v2.xor(reply))
        }
    }
}

/** After Caterina.c of the Leonardo and Micro. */
private class FakeLeonardo : FakeBoard(32 * 1024) {
    private var address = 0

    override fun process() {
        while (input.isNotEmpty()) {
            val command = input.first().toInt().toChar()
            when (command) {
                'S' -> { take(1); send(*"CATERIN".toByteArray()) }
                's' -> { take(1); send(0x87.toByte(), 0x95.toByte(), 0x1E) }
                'b' -> { take(1); send('Y'.code.toByte(), 0, 0x80.toByte()) }
                'A' -> { val c = take(3); address = (u(c[1]) shl 9) or (u(c[2]) shl 1); send(0x0D) }
                'B' -> {
                    val c = take(4)
                    val data = take((u(c[1]) shl 8) or u(c[2]))
                    data.copyInto(flash, address)
                    send(0x0D)
                }
                'g' -> { val c = take(4); send(*flash.copyOfRange(address, address + ((u(c[1]) shl 8) or u(c[2])))) }
                'P', 'L' -> { take(1); send(0x0D) }
                'E' -> { take(1); left = true; send(0x0D) }
                else -> { take(1); send('?'.code.toByte()) }
            }
        }
    }
}

class AvrBootloadersTest {
    @Test
    fun megaTakesAnImageBeyond128KB() {
        val board = FakeMega()
        val image = ByteArray(200_001) { (it * 7 + it / 256).toByte() }
        var progress = 0f
        Stk500v2(board, sleep = {}).upload(image) { progress = it }
        assertArrayEquals(image, board.flash.copyOfRange(0, image.size))
        assertEquals(1f, progress)
        assertTrue(board.left)
    }

    @Test
    fun megaNoticesABadWrite() {
        val error = assertThrows(UploadException::class.java) { Stk500v2(FakeMega(broken = true), sleep = {}).upload(ByteArray(600) { 9 }) {} }
        assertEquals("Verification failed at 0x00000", error.message)
    }

    @Test
    fun leonardoTakesAnImage() {
        val board = FakeLeonardo()
        val image = ByteArray(5001) { (it * 13).toByte() }
        Avr109(board).upload(image) {}
        assertArrayEquals(image, board.flash.copyOfRange(0, image.size))
        assertTrue(board.left)
    }

    @Test
    fun pageSizes() {
        assertEquals(64, avrPageSize("atmega8"))
        assertEquals(128, avrPageSize("atmega328p"))
        assertEquals(256, avrPageSize("atmega1280"))
    }
}
