package com.l0gic0l.anduino.serial

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SerialTextTest {
    @Test
    fun plotterParsesIde2Formats() {
        assertEquals(listOf("value 1" to 1f, "value 2" to 2.5f, "value 3" to -3f), PlotterParser.parse("1 2.5 -3"))
        assertEquals(listOf("value 1" to 1f, "value 2" to 2f), PlotterParser.parse("1,2\r"))
        assertEquals(listOf("temp" to 21.5f, "hum" to 40f), PlotterParser.parse("temp:21.5,hum:40"))
        assertEquals(listOf("Temp C" to 21.5f, "RH %" to 40f), PlotterParser.parse("Temp C:21.5\tRH %:40"))
        assertEquals(listOf("a" to 1f, "b" to 2f), PlotterParser.parse("a:1 b:2"))
        assertTrue(PlotterParser.parse("Booting...").isEmpty())
        assertTrue(PlotterParser.parse("").isEmpty())
    }

    @Test
    fun plotterDataKeepsWindowAndAlignsSeries() {
        val d = PlotterData(capacity = 10)
        repeat(15) { d.add(listOf("a" to it.toFloat())) }
        d.add(listOf("a" to 1f, "b" to 100f))
        assertEquals(10, d.size)
        assertEquals(listOf("a", "b"), d.labels)
        assertTrue(d.value(0, 1).isNaN())
        assertEquals(100f, d.value(9, 1))
        assertEquals(1f to 100f, d.range { true })
        assertEquals(1f to 14f, d.range { it == 0 })
    }

    @Test
    fun lineAssemblerHandlesSplitUtf8AndCrLf() {
        val la = LineAssembler()
        val bytes = "Grüße\r\nok\nlast".toByteArray()
        val lines = ArrayList<String>()
        // Feed one byte at a time to split the multi-byte characters.
        for (b in bytes) lines += la.feed(byteArrayOf(b))
        assertEquals(listOf("Grüße", "ok"), lines)
        assertEquals("last", la.pending)
    }

    @Test
    fun theLogIsWhatTheMonitorShows() {
        val lines = listOf(MonitorLine(0, 1_000, "ready"), MonitorLine(1, 1_250, "on", outgoing = true))
        assertEquals("ready\non\n", SerialExport.log(lines, timestamps = false))
        val stamped = SerialExport.log(lines, timestamps = true).lines()
        assertTrue(stamped[0], stamped[0].endsWith(":01.000 -> ready"))
        assertTrue(stamped[1], stamped[1].endsWith(":01.250 <- on"))
    }

    @Test
    fun theCsvLeavesOutWhatWasNotSent() {
        val d = PlotterData(capacity = 10)
        d.add(listOf("t" to 21.5f), 5_000)
        d.add(listOf("hum, %" to 40f), 5_100)
        d.add(listOf("t" to 22f, "hum, %" to 41f), 5_250)
        assertEquals("ms,t,\"hum, %\"\n0,21.5,\n100,,40.0\n250,22.0,41.0\n", SerialExport.csv(d.snapshot()))
        // Times go with their rows when the window moves on.
        repeat(9) { d.add(listOf("t" to 1f), 6_000L + it) }
        assertEquals(10, d.snapshot().times.size)
        assertEquals(5_250L, d.snapshot().times.first())
    }

    @Test
    fun sentMessagesAreListedOnceNewestFirst() {
        assertEquals(listOf("b", "a"), SerialExport.remember(listOf("a", "b"), "b"))
        assertEquals(listOf("a"), SerialExport.remember(listOf("a"), " "))
        assertEquals(12, (1..20).fold(emptyList<String>()) { l, i -> SerialExport.remember(l, "$i") }.size)
    }
}
