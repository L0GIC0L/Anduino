package com.l0gic0l.anduino.core

import org.junit.Assert.assertEquals
import org.junit.Test

class CrashDecoderTest {
    @Test
    fun readsWhatAddr2lineSays() {
        val frames = CrashDecoder.parse(
            """
            |0x400d15f1: readSensor(int*) at /data/linux/rootfs/root/Arduino/SmartDial/SmartDial.ino:12
            | (inlined by) loop() at /data/linux/rootfs/root/Arduino/SmartDial/SmartDial.ino:20
            |0x400d2f7d: loopTask(void*) at /root/.arduino15/packages/esp32/hardware/esp32/3.0.7/cores/esp32/main.cpp:74 (discriminator 1)
            |0x40088b9d: vPortTaskWrapper at /IDF/components/freertos/port/xtensa/../../port.c:162
            |0x40081234: memcpy at ??:?
            |0x00000010: ?? ??:0
            """.trimMargin(),
        )
        assertEquals(listOf("readSensor(int*)", "loop()", "loopTask(void*)", "vPortTaskWrapper", "memcpy", "Unknown"), frames.map { it.function })
        assertEquals(listOf(12, 20, 74, 162, 0, 0), frames.map { it.line })
        assertEquals(listOf(false, true, false, false, false, false), frames.map { it.inlined })
        assertEquals(0x400d15f1, frames[1].address)
        assertEquals("/IDF/components/freertos/port.c", frames[3].path)
        assertEquals(listOf(null, null), frames.takeLast(2).map { it.path })
    }

    @Test
    fun findsTheToolBesideTheCompiler() {
        assertEquals("xtensa-esp32-elf-", CrashDecoder.toolPrefix("xtensa-esp32-elf-g++"))
        assertEquals("riscv32-esp-elf-", CrashDecoder.toolPrefix("riscv32-esp-elf-gcc"))
        assertEquals("xtensa-lx106-elf-", CrashDecoder.toolPrefix("/x/bin/xtensa-lx106-elf-g++"))
    }
}
