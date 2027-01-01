package com.l0gic0l.anduino.core

import com.l0gic0l.anduino.env.OutputLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProblemTest {
    @Test
    fun readsGccLines() {
        assertEquals(
            Problem("/data/x/Blink/Blink.ino", 7, 3, "'foo' was not declared in this scope", true),
            Problem.parse("/data/x/Blink/Blink.ino:7:3: error: 'foo' was not declared in this scope"),
        )
        assertEquals(false, Problem.parse("/x/a.h:12: warning: \"A\" redefined")?.isError)
        assertEquals("Adafruit_BME280.h", Problem.parse("/x/a.ino:1:10: fatal error: Adafruit_BME280.h: No such file or directory")?.missingHeader)
        assertNull(Problem.parse("/x/a.ino:7:3: note: suggested alternative: 'bar'"))
        assertNull(Problem.parse("/x/a.ino: In function 'void setup()':"))
        assertNull(Problem.parse("Sketch uses 289589 bytes (22%) of program storage space."))
    }

    @Test
    fun forgetsWhatWasOnlyMissingWhileLookingForLibraries() {
        val p = CompileProgress(showCommands = false)
        p.accept(OutputLine("Detecting libraries used...", false))
        p.accept(OutputLine("/x/a.ino:1:10: fatal error: Servo.h: No such file or directory", true))
        assertEquals(1, p.problems.size)
        p.accept(OutputLine("Compiling sketch...", false))
        repeat(2) { p.accept(OutputLine("/x/a.ino:4:1: error: expected ';'", true)) }
        assertEquals(listOf(4), p.problems.map { it.line })
    }

    @Test
    fun keepsAnErrorThatIsReadBeforeTheLineOfItsPhase() {
        val p = CompileProgress(showCommands = false)
        p.accept(OutputLine("/x/a.ino:4:1: error: expected ';'", true))
        p.accept(OutputLine("Compiling sketch...", false))
        assertEquals(listOf(4), p.problems.map { it.line })
    }
}
