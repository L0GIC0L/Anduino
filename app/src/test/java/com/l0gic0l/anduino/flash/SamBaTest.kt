package com.l0gic0l.anduino.flash

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** After Arduino's sam_ba_monitor.c, with a flash that has to be erased before it is written, as the real one. */
private class FakeSam(private val m4: Boolean, private val broken: Boolean = false, private val additions: String = "XYZ") : SerialTransport {
    override val usbVendorId: Int? = 0x2341
    override val usbProductId: Int? = 0x0054
    val flash = ByteArray((if (m4) 512 else 256) * 1024) { 0x55 }
    val changes = mutableListOf<String>()
    private var ram = ByteArray(0)
    private var awaited = 0
    private var address = 0L
    private val output = ArrayDeque<Byte>()

    private fun send(data: ByteArray) = output.addAll(data.toList())
    private fun word(value: Long) = ByteArray(4) { (value shr (8 * it)).toByte() }

    override fun write(data: ByteArray) {
        if (awaited > 0) {
            assertEquals("the data goes out by itself", awaited, data.size)
            ram = data.copyOf()
            changes[changes.lastIndex] += " crc=%04x".format(SamBa.crc16(data))
            awaited = 0
            return
        }
        val command = String(data, Charsets.US_ASCII)
        assertTrue(command, command.endsWith("#") && command.count { it == '#' } == 1)
        val body = command.dropLast(1)
        val n = body.drop(1).split(',').filter { it.isNotEmpty() }.map { it.toLong(16) }
        if (body[0] in "SWXY") changes += body
        when (body[0]) {
            'N' -> send("\n\r".toByteArray())
            'V' -> send("v2.0 [Arduino:$additions] Mar 20 2019 11:03:47\n\r".toByteArray())
            'S' -> awaited = n[1].toInt()
            'X' -> { flash.fill(-1, n[0].toInt()); send("X\n\r".toByteArray()) }
            'Y' -> {
                if (n[1] > 0) for (i in 0 until n[1].toInt()) flash[n[0].toInt() + i] = (flash[n[0].toInt() + i].toInt() and ram[i].toInt()).toByte()
                if (broken && n[1] > 0) flash[n[0].toInt() + 70] = 0
                send("Y\n\r".toByteArray())
            }
            'Z' -> send("Z%08X#\n\r".format(SamBa.crc16(flash.copyOfRange(n[0].toInt(), (n[0] + n[1]).toInt()))).toByteArray())
            'R' -> { assertTrue(n[1] < 64); send(flash.copyOfRange(n[0].toInt(), (n[0] + n[1]).toInt())) }
            'o' -> send(byteArrayOf(if (n[0] == 0x41004012L) 1 else 0))
            'w' -> send(
                word(
                    when (n[0]) {
                        0xE000ED00L -> if (m4) 0x410FC241 else 0x410CC601
                        0x41002018L -> if (m4) 0x60060305 else 0x10010305
                        0x41004014L -> 1
                        else -> 0
                    },
                ),
            )
            'W' -> when {
                n[0] == (if (m4) 0x41004014L else 0x4100401CL) -> address = if (m4) n[1] else n[1] * 2
                n[0] == 0x41004000L && n[1] == 0xA502L -> flash.fill(-1, address.toInt(), address.toInt() + 256)
                n[0] == 0x41004004L && n[1] == 0xA501L -> flash.fill(-1, address.toInt(), address.toInt() + 8192)
            }
        }
    }

    override fun read(buf: ByteArray, timeoutMs: Int): Int {
        var n = 0
        while (n < minOf(buf.size, 64) && output.isNotEmpty()) buf[n++] = output.removeFirst()
        return n
    }

    override fun setDtr(value: Boolean) {}
    override fun setRts(value: Boolean) {}
    override fun setBaudRate(baud: Int) {}
    override fun purgeInput() = output.clear()
}

class SamBaTest {
    private val image = File("src/test/resources/bossac/image.bin").readBytes()

    /** What changes the chip, as bossac 1.9.1 sent it to a simulated chip with the same image. */
    private fun bossac(name: String) = File("src/test/resources/bossac/$name.txt").readLines()

    private fun check(board: FakeSam, offset: Int, eraseAll: Boolean, trace: String) {
        var last = 0f
        SamBa(board).upload(image, offset, eraseAll) { assertTrue(it > last); last = it }
        assertEquals(1f, last, 0.001f)
        assertEquals(bossac(trace), board.changes)
        assertArrayEquals(image, board.flash.copyOfRange(offset, offset + image.size))
        assertTrue("the boot loader is left alone", board.flash.take(offset).all { it == 0x55.toByte() })
        assertEquals("what is behind the sketch", if (eraseAll) -1 else 0x55, board.flash.last().toInt())
    }

    @Test fun uploadsToASamd21AsBossac() = check(FakeSam(m4 = false), 0x2000, eraseAll = true, "d21")

    @Test fun erasesOnlyWhatTheSketchNeeds() = check(FakeSam(m4 = false), 0x2000, eraseAll = false, "d21-rows")

    @Test fun uploadsToASamd51AsBossac() = check(FakeSam(m4 = true), 0x4000, eraseAll = false, "d51")

    @Test
    fun refusesWhatWouldGoWrong() {
        fun message(board: FakeSam, offset: Int = 0x2000, data: ByteArray = image): String {
            val before = board.flash.copyOf()
            val message = assertThrows(UploadException::class.java) { SamBa(board).upload(data, offset, true) {} }.message!!
            if ("Verification" !in message) assertArrayEquals(before, board.flash)
            return message
        }
        assertTrue("overwrite the boot loader" in message(FakeSam(m4 = false), 0))
        assertTrue("overwrite the boot loader" in message(FakeSam(m4 = true), 0x2000))
        assertTrue("too big" in message(FakeSam(m4 = false), data = ByteArray(256 * 1024)))
        assertTrue("no Arduino additions" in message(FakeSam(m4 = false, additions = "XY")))
        assertTrue("Verification failed at 0x2000" in message(FakeSam(m4 = false, broken = true)))
    }

    @Test
    fun theOffsetComesFromTheCore() {
        fun of(vararg p: Pair<String, String>) = SamBaPlan.of(mapOf(*p))
        // Arduino's core does not say, as its own bossac knows the place.
        assertEquals(SamBaPlan(0x2000, true), of("tools.bossac.upload.pattern" to "\"{path}/{cmd}\" -U true -i -e -w -v \"a b.bin\" -R", "upload.tool" to "bossac", "build.mcu" to "cortex-m0plus"))
        assertEquals(SamBaPlan(0x4000, false), of("tools.bossac18.upload.pattern" to "\"{path}/{cmd}\" -U -i --offset={upload.offset} -w -v \"a.bin\" -R", "upload.tool" to "bossac18", "upload.offset" to "0x4000", "build.mcu" to "cortex-m4"))
        assertEquals(SamBaPlan(0x4000, true), of("upload.tool" to "bossac", "build.mcu" to "cortex-m4"))
    }
}
