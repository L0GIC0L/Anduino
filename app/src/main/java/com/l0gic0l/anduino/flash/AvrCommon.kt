package com.l0gic0l.anduino.flash

import java.io.IOException

/** Reads answers of a known length, and keeps what a USB packet brought beyond that for the next one. */
internal class ByteReader(private val port: SerialTransport) {
    private val buf = ByteArray(1024)
    private var from = 0
    private var to = 0

    fun exactly(n: Int, timeoutMs: Int): ByteArray {
        val out = ByteArray(n)
        var have = 0
        val deadline = System.currentTimeMillis() + timeoutMs
        while (have < n) {
            if (from == to) {
                val left = deadline - System.currentTimeMillis()
                if (left <= 0) throw IOException("Timeout ($have/$n bytes)")
                from = 0
                to = port.read(buf, left.toInt().coerceIn(1, 100))
            }
            val take = minOf(to - from, n - have)
            System.arraycopy(buf, from, out, have, take)
            from += take
            have += take
        }
        return out
    }
}

/** Toggling DTR/RTS pulses the reset line through the board's 100 nF capacitor. */
internal fun resetByDtr(port: SerialTransport, sleep: (Long) -> Unit) {
    port.setDtr(false)
    port.setRts(false)
    sleep(250)
    port.setDtr(true)
    port.setRts(true)
    sleep(50)
    port.purgeInput()
}

/** Flash is written in words of two bytes. */
internal fun evenLength(data: ByteArray): ByteArray = if (data.size % 2 == 0) data else data + 0xFF.toByte()

/** Bytes in a flash page of [mcu], as in avrdude.conf. */
internal fun avrPageSize(mcu: String?): Int = when (mcu?.lowercase()) {
    "atmega8", "atmega8a", "atmega48", "atmega48p", "atmega88", "atmega88p", "atmega88pa" -> 64
    "atmega640", "atmega1280", "atmega1281", "atmega2560", "atmega2561", "atmega644", "atmega644p", "atmega1284", "atmega1284p" -> 256
    else -> 128
}
