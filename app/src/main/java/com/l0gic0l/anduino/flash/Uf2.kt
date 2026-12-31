package com.l0gic0l.anduino.flash

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** What a UF2 file writes into flash: sectors of 4 KB by their address, with the gaps erased (0xFF). */
class Uf2(val sectors: Map<Long, ByteArray>, val family: Long?) {
    val size: Int get() = sectors.size * SECTOR

    companion object {
        const val SECTOR = 4096
        const val RP2040 = 0xE48BFF56L
        const val RP2350_ARM = 0xE48BFF59L
        const val RP2350_RISCV = 0xE48BFF5AL
        /** Blocks for any chip. The Pico SDK begins its files with one, which works around an error of the RP2350's own drive. */
        private const val ABSOLUTE = 0xE48BFF57L

        private const val BLOCK = 512
        private const val MAGIC_START = 0x0A324655
        private const val MAGIC_SECOND = 0x9E5D5157.toInt()
        private const val MAGIC_END = 0x0AB16F30
        private const val NOT_MAIN_FLASH = 0x1
        private const val HAS_FAMILY = 0x2000

        fun parse(file: ByteArray): Uf2 {
            if (file.isEmpty() || file.size % BLOCK != 0) throw UploadException("Not a UF2 file")
            val sectors = sortedMapOf<Long, ByteArray>()
            var family: Long? = null
            for (start in file.indices step BLOCK) {
                val block = ByteBuffer.wrap(file, start, BLOCK).slice().order(ByteOrder.LITTLE_ENDIAN)
                if (block.getInt(0) != MAGIC_START || block.getInt(4) != MAGIC_SECOND || block.getInt(508) != MAGIC_END) throw UploadException("Not a UF2 file")
                val flags = block.getInt(8)
                if (flags and NOT_MAIN_FLASH != 0) continue
                val address = block.getInt(12).toLong() and 0xFFFFFFFFL
                val size = block.getInt(16)
                if (size !in 1..476) throw UploadException("Damaged UF2 file")
                if (flags and HAS_FAMILY != 0) {
                    val id = block.getInt(28).toLong() and 0xFFFFFFFFL
                    if (id == ABSOLUTE) continue
                    family = id
                }
                for (i in 0 until size) {
                    val at = address + i
                    sectors.getOrPut(at - at % SECTOR) { ByteArray(SECTOR) { 0xFF.toByte() } }[(at % SECTOR).toInt()] = file[start + 32 + i]
                }
            }
            if (sectors.isEmpty()) throw UploadException("The UF2 file has nothing to write")
            return Uf2(sectors, family)
        }
    }
}
