package com.l0gic0l.anduino.serial

/** A crash that an ESP32 or ESP8266 reported on its serial port. Addresses are of code, the innermost call first. */
data class Crash(
    val reason: String,
    /** Where it happened, and what called that. */
    val calls: List<Long>,
    /** Addresses that were on the stack. Some are left over from earlier calls. */
    val stack: List<Long>,
    /** The start of the SHA-256 of the firmware, where the board tells it. */
    val firmware: String?,
) {
    /** What usually causes it, in a sentence; null when there is nothing to add. */
    val hint: String? get() = HINTS.firstOrNull { (key, _) -> reason.contains(key, ignoreCase = true) }?.second

    private companion object {
        val HINTS = listOf(
            "LoadStoreAlignment" to "It read or wrote a number at an address that does not suit its size.",
            "LoadProhibited" to "It read through a pointer that is null or no longer valid.",
            "StoreProhibited" to "It wrote through a pointer that is null or no longer valid.",
            "Load access" to "It read through a pointer that is null or no longer valid.",
            "Store access" to "It wrote through a pointer that is null or no longer valid.",
            "InstrFetchProhibited" to "It called a function through a pointer that is null or wrong.",
            "InstructionFetchError" to "It called a function through a pointer that is null or wrong.",
            "Instruction access" to "It called a function through a pointer that is null or wrong.",
            "IntegerDivideByZero" to "It divided a whole number by zero.",
            "stack overflow" to "A task ran out of stack: large local arrays or a function that calls itself too deep.",
            "Stack canary" to "A task ran out of stack: large local arrays or a function that calls itself too deep.",
            "Interrupt wdt" to "An interrupt handler or a part with interrupts off took too long.",
            "Task watchdog" to "The code ran too long without a pause. A delay(1) or yield() in long loops helps.",
            "WDT" to "The code ran too long without a pause. A delay(1) or yield() in long loops helps.",
            "Cache disabled" to "Code or data in flash was used while the flash was being written. Interrupt handlers need IRAM_ATTR.",
            "abort" to "The program stopped itself, often because memory ran out or a library found an error.",
            "assert" to "A check in a library failed.",
        )
    }
}

/**
 * Picks crash reports out of what a board prints, a line at a time: the panic handler of ESP32s with Xtensa and RISC-V
 * cores, and the ESP8266's exceptions and watchdog resets.
 */
class CrashWatcher {
    private var reason: String? = null
    private val calls = LinkedHashSet<Long>()
    private val stack = LinkedHashSet<Long>()
    private var firmware: String? = null
    private var section = Section.NONE
    /** Lines since the report began or went on; a report does not have long gaps. */
    private var idle = 0

    private enum class Section { NONE, ESP8266_STACK, RISCV_STACK }

    fun reset() {
        reason = null
        calls.clear()
        stack.clear()
        firmware = null
        section = Section.NONE
        idle = 0
    }

    /** Reads a line. Returns the report so far when the line adds something to it that can be looked up. */
    fun feed(line: String): Crash? {
        val started = START.firstNotNullOfOrNull { it.find(line) }
        if (started != null && (reason == null || calls.isNotEmpty() || idle > MAX_GAP)) {
            reset()
            reason = describe(started)
            return null
        }
        if (reason == null && !line.contains("Backtrace:")) return null
        val before = calls.size + stack.size
        when {
            line.contains("Backtrace:") -> {
                // A panic ends with its backtrace, so another one is of something else.
                if (reason == null) reason = "Backtrace"
                PAIR.findAll(line.substringAfter("Backtrace:")).forEach { call(hex(it.groupValues[1])) }
            }
            line.startsWith(">>>stack>>>") -> section = Section.ESP8266_STACK
            line.startsWith("<<<stack<<<") -> section = Section.NONE
            line.startsWith("Stack memory:") -> section = Section.RISCV_STACK
            line.contains("ELF file SHA256:") -> {
                firmware = line.substringAfter("SHA256:").trim().trimEnd('.').lowercase().takeIf { it.length >= 8 && it.all { c -> c in HEX } }
                section = Section.NONE
                if (firmware != null && before > 0) return report()
            }
            line.startsWith("Rebooting") -> {
                reason = null
                return null
            }
            section != Section.NONE -> words(line)
            else -> registers(line)
        }
        if (calls.size + stack.size > before) {
            idle = 0
            return report()
        }
        if (++idle > MAX_GAP) reason = null
        return null
    }

    private fun report() = Crash(reason ?: "Backtrace", calls.toList(), (stack - calls).take(MAX_STACK), firmware)

    private fun registers(line: String) {
        ESP32_PC.find(line)?.let { call(hex(it.groupValues[1])) }
        RISCV_PC.find(line)?.let { m ->
            call(hex(m.groupValues[1]))
            call(hex(m.groupValues[2]))
        }
        ESP8266_EPC.find(line)?.let { call(hex(it.groupValues[1])) }
    }

    private fun words(line: String) {
        val riscv = section == Section.RISCV_STACK
        val data = line.substringAfter(':', "")
        WORD.findAll(data).map { hex(it.groupValues[1]) }.filter { if (riscv) isRiscvCode(it) else isEsp8266Code(it) }.forEach { stack += it }
    }

    private fun call(address: Long) {
        // Windowed calls leave the window's size in the top bits.
        val fixed = if (address in 0x80000000L..0xBFFFFFFFL) (address and 0x3FFFFFFFL) or 0x40000000L else address
        if (fixed in 0x40000000L..0x4FFFFFFFL) calls += fixed
    }

    private companion object {
        const val MAX_GAP = 40
        const val MAX_STACK = 24
        const val HEX = "0123456789abcdef"

        val START = listOf(
            Regex("""Guru Meditation Error: Core\s+\d+ panic'ed \(([^)]+(?:\([^)]*\))?[^)]*)\)"""),
            Regex("""(abort\(\)) was called at PC"""),
            Regex("""(assert failed: .+)"""),
            Regex("""\*\*\*ERROR\*\*\* (A stack overflow in task \S+)"""),
            Regex("""(Task watchdog got triggered)"""),
            Regex("""^Exception \((\d+)\):"""),
            Regex("""^(Soft WDT reset)"""),
            Regex("""^Panic (.+)"""),
        )
        val PAIR = Regex("""0x([0-9a-fA-F]{8}):\s*0x[0-9a-fA-F]{8}""")
        val ESP32_PC = Regex("""^PC\s*:\s*0x([0-9a-fA-F]{8})""")
        val RISCV_PC = Regex("""^MEPC\s*:\s*0x([0-9a-fA-F]{8})\s+RA\s*:\s*0x([0-9a-fA-F]{8})""")
        val ESP8266_EPC = Regex("""^epc1=0x([0-9a-fA-F]{8})""")
        val WORD = Regex("""\b(?:0x)?([0-9a-fA-F]{8})\b""")

        val ESP8266_CAUSES = mapOf(
            0 to "IllegalInstruction", 3 to "LoadStoreError", 6 to "IntegerDivideByZero", 9 to "LoadStoreAlignment", 20 to "InstrFetchProhibited",
            28 to "LoadProhibited", 29 to "StoreProhibited",
        )

        fun hex(text: String) = text.toLong(16)
        fun isRiscvCode(a: Long) = a in 0x40000000L..0x407FFFFFL || a in 0x40800000L..0x40FFFFFFL || a in 0x42000000L..0x43FFFFFFL
        fun isEsp8266Code(a: Long) = a in 0x40100000L..0x4010FFFFL || a in 0x40200000L..0x402FFFFFL

        fun describe(m: MatchResult): String {
            val text = m.groupValues[1].trim()
            return text.toIntOrNull()?.let { ESP8266_CAUSES[it] ?: "Exception $it" } ?: text
        }
    }
}
