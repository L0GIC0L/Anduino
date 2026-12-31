package com.l0gic0l.anduino.serial

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashWatcherTest {
    private fun read(text: String): Crash? {
        val watcher = CrashWatcher()
        return text.trimIndent().lines().mapNotNull(watcher::feed).lastOrNull()
    }

    private fun hex(vararg text: String) = text.map { it.toLong(16) }

    @Test
    fun esp32() {
        val crash = read(ESP32)!!
        assertEquals("LoadProhibited", crash.reason)
        assertEquals(hex("400d15f1", "400d1625", "400d2f7d", "40088b9d"), crash.calls)
        assertEquals("5dc8a1b2c3d4e5f6", crash.firmware)
        assertTrue(crash.hint!!.contains("pointer"))
        assertEquals(emptyList<Long>(), crash.stack)
    }

    @Test
    fun esp32AbortAndCorruptBacktrace() {
        val crash = read(
            """
            abort() was called at PC 0x400d2f11 on core 1

            Backtrace: 0x40083a4d:0x3ffb1f50 0x800d2f11:0x3ffb1f90 |<-CORRUPTED
            """,
        )!!
        assertEquals("abort()", crash.reason)
        // Return addresses of windowed calls carry the window's size in the top bits.
        assertEquals(hex("40083a4d", "400d2f11"), crash.calls)
    }

    @Test
    fun riscV() {
        val crash = read(
            """
            Guru Meditation Error: Core  0 panic'ed (Store access fault). Exception was unhandled.

            Core  0 register dump:
            MEPC    : 0x42000012  RA      : 0x42000a56  SP      : 0x3fc93e40  GP      : 0x3fc8b200
            TP      : 0x3fc93e90  T0      : 0x4005890e  T1      : 0x20000000  T2      : 0x00000000

            Stack memory:
            3fc93e40: 0x00000000 0x42000a56 0x3fc8c000 0x4200301e 0x00000000 0x4038a2b0 0x00000000 0x00000000

            ELF file SHA256: 0123456789abcdef
            Rebooting...
            """,
        )!!
        assertEquals("Store access fault", crash.reason)
        assertEquals(hex("42000012", "42000a56"), crash.calls)
        assertEquals(hex("4200301e", "4038a2b0"), crash.stack)
        assertEquals("0123456789abcdef", crash.firmware)
    }

    @Test
    fun esp8266() {
        val crash = read(
            """
            Exception (28):
            epc1=0x40201234 epc2=0x00000000 epc3=0x00000000 excvaddr=0x00000000 depc=0x00000000

            >>>stack>>>

            ctx: cont
            sp: 3ffffdc0 end: 3fffffc0 offset: 0190
            3fffff50:  00000000 3ffee4f8 40202b5c 40100a1c
            3fffff60:  feefeffe feefeffe 3ffee524 40201234
            <<<stack<<<
            40209999
            """,
        )!!
        assertEquals("LoadProhibited", crash.reason)
        assertEquals(hex("40201234"), crash.calls)
        assertEquals(hex("40202b5c", "40100a1c"), crash.stack)
    }

    @Test
    fun theLastOfSeveralCrashesCounts() {
        val watcher = CrashWatcher()
        val lines = ESP32.trimIndent().lines()
        assertEquals("LoadProhibited", lines.mapNotNull(watcher::feed).last().reason)
        val next = lines.map { it.replace("LoadProhibited", "IntegerDivideByZero").replace("400d15f1", "400d9999") }.mapNotNull(watcher::feed).last()
        assertEquals("IntegerDivideByZero", next.reason)
        assertEquals(0x400d9999, next.calls.first())
    }

    @Test
    fun ordinaryOutputIsNoCrash() {
        assertNull(read("temp:22.0,hum:41.5\nPC      : 0x400d15f1\n0x400d15f1:0x3ffb27d0\nException handling is off\n40201234 40201234"))
    }

    companion object {
        const val ESP32 = """
            Guru Meditation Error: Core  1 panic'ed (LoadProhibited). Exception was unhandled.

            Core  1 register dump:
            PC      : 0x400d15f1  PS      : 0x00060830  A0      : 0x800d1628  A1      : 0x3ffb27d0
            A2      : 0x00000000  A3      : 0x3f400120  A4      : 0x3ffc1b30  A5      : 0x00000001
            EXCVADDR: 0x00000000  LBEG    : 0x400014fd  LEND    : 0x4000150d  LCOUNT  : 0xffffffff


            Backtrace: 0x400d15f1:0x3ffb27d0 0x400d1625:0x3ffb27f0 0x400d2f7d:0x3ffb2810 0x40088b9d:0x3ffb2830




            ELF file SHA256: 5dc8a1b2c3d4e5f6

            Rebooting...
            ets Jul 29 2019 12:21:46
            """
    }
}
