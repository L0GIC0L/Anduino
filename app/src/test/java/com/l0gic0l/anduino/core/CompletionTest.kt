package com.l0gic0l.anduino.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CompletionTest {
    @get:Rule val folder = TemporaryFolder()

    private val display = """
        #ifndef _GLASS_H
        #define _GLASS_H
        #include "Print.h"
        #define SCREEN_WHITE 1 ///< White
        #define swapped(a, b) (b, a)
        namespace glass { class Font; }
        /** A display. */
        class GLASS_API Glass : public Print, protected Hidden {
        public:
          Glass(uint8_t w, uint8_t h, TwoWire *twi = &Wire);
          ~Glass(void);
          bool begin(uint8_t vcc = 0x02, uint8_t addr = 0);
          virtual void drawPixel(int16_t x, int16_t y, uint16_t color);
          inline void clear() { if (buffer) { memset(buffer, 0, 10); } }
          uint8_t *getBuffer(void);
          Canvas canvas();
          static const int WIDTH = 128, HEIGHT = 64;
          enum Rotation { NONE, HALF };
          enum class Speed : uint8_t { SLOW = 1, FAST };
          bool operator==(const Glass &other) const;
        protected:
          void secret();
        private:
          uint8_t *buffer;
        };
        typedef Glass Screen;
        extern Glass Display;
        #endif
    """.trimIndent()
    private val print = "class Print {\n int private_one;\n public:\n  size_t print(const String &s);\n  size_t print(int n, int base = 10);\n  template<typename T> size_t println(T value) { return 1; }\n};\nstruct Canvas { int width; void fill(int color); };"

    private fun index(): HeaderIndex {
        fun write(path: String, text: String) = File(folder.root, path).apply { parentFile?.mkdirs() }.writeText(text)
        write("libraries/Glass/src/Glass.h", display)
        write("libraries/Old/Old.h", "void oldOne(int a);")
        write("packages/esp32/hardware/esp32/3.1.0/cores/esp32/Arduino.h", "#include \"Print.h\"\n#include \"Serial.h\"\nvoid pinMode(uint8_t pin, uint8_t mode);")
        write("packages/esp32/hardware/esp32/3.1.0/cores/esp32/Print.h", print)
        write("packages/esp32/hardware/esp32/3.1.0/cores/esp32/Serial.h", "class HardwareSerial : public Print { public: void begin(unsigned long baud); };\nextern HardwareSerial Serial0;\n#define Serial Serial0\n")
        write("packages/esp32/hardware/esp32/3.1.0/libraries/WiFi/src/WiFi.h", "class WiFiClass { public: int status(); };\nextern WiFiClass WiFi;")
        return HeaderIndex { HeaderIndex.places(File(folder.root, "libraries"), File(folder.root, "packages"), "esp32:esp32:esp32s3:CDCOnBoot=cdc") }
    }

    private fun names(before: String): List<String> {
        val own = factsIn(before)
        return complete(before, listOf(own), index().load(own.includes, null)).items.map { it.name + (it.arguments?.let { a -> "($a)" } ?: "") }
    }

    @Test
    fun readsWhatAHeaderOffers() {
        val facts = factsIn(display)
        assertEquals(listOf("Print.h"), facts.includes)
        assertEquals(listOf("Print", "Hidden"), facts.types["Glass"])
        assertEquals(listOf("Glass"), facts.types["Screen"])
        assertEquals(
            listOf("Rotation", "NONE", "HALF", "Speed", "begin", "drawPixel", "clear", "getBuffer", "canvas", "WIDTH", "HEIGHT").sorted(),
            facts.symbols.filter { it.owner == "Glass" }.map { it.name }.sorted(),
        )
        assertEquals(listOf("SLOW", "FAST"), facts.symbols.filter { it.owner == "Speed" }.map { it.name })
        assertEquals(listOf("SCREEN_WHITE", "swapped", "Glass", "Screen", "Display"), facts.symbols.filter { it.owner.isEmpty() }.map { it.name })
    }

    @Test
    fun membersOfAnObject() {
        val sketch = "#include <Glass.h>\nGlass oled(128, 64);\nScreen *second;\nvoid setup() {\n  "
        assertTrue(names(sketch + "oled.").containsAll(listOf("begin(uint8_t vcc = 0x02, uint8_t addr = 0)", "print(const String &s)", "println(T value)", "clear()")))
        assertEquals(listOf("drawPixel(int16_t x, int16_t y, uint16_t color)"), names(sketch + "oled.dr"))
        assertEquals(listOf("getBuffer()"), names(sketch + "second->get"))
        assertEquals(listOf("getBuffer()"), names(sketch + "Display.getB"))
        assertEquals(listOf("fill(int color)"), names(sketch + "oled.canvas().f"))
        assertEquals(listOf("HALF", "HEIGHT"), names(sketch + "Glass::H"))
        assertTrue(names(sketch + "oled.").none { it.startsWith("secret") || it.startsWith("buffer") })
        assertEquals(emptyList<String>(), names(sketch + "unknown."))
    }

    @Test
    fun theCoreIsAlwaysThere() {
        assertEquals(listOf("begin(unsigned long baud)"), names("void setup() {\n  Serial.b"))
        assertEquals(listOf("pinMode(uint8_t pin, uint8_t mode)"), names("void setup() {\n  pin"))
        assertEquals(emptyList<String>(), names("void setup() {\n  WiFi.st"))
        assertEquals(listOf("status()"), names("#include <WiFi.h>\nvoid setup() {\n  WiFi.st"))
    }

    @Test
    fun theSketchCompletesItself() = assertEquals(
        listOf("readKnob(int pin)", "readLater()"),
        names("struct Knob { int pin; };\nint readKnob(int pin) { return 1; }\nvoid readLater();\nvoid loop() {\n  rea"),
    )

    @Test
    fun quietWhereItIsNotCode() {
        for (end in listOf("// oled.", "/* oled.", "\"oled.", "3.", "1.5", "o")) assertEquals(end, emptyList<String>(), names("#include <Glass.h>\nGlass oled(1, 2);\nvoid setup() {\n  $end"))
    }

    @Test
    fun headersThatCanBeIncluded() = assertEquals(listOf("Glass.h", "Old.h", "WiFi.h"), index().headers())
}
