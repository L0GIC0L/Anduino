package com.l0gic0l.anduino.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SketchIndexTest {
    private fun names(code: String) = definitionsIn("/s/a.ino", code).map { "${it.line} ${it.name}" + if (it.isType) "" else "(${it.arguments})" }

    @Test
    fun listsTheFunctionsOfASketch() = assertEquals(
        listOf("6 setup()", "10 loop()", "18 readTemperature(int pin, float offset)", "23 ISR(TIMER1_COMPA_vect)"),
        names(
            """
            #include <Wire.h>
            #define TWICE(x) { \
              x; x; }
            int pins[] = {1, 2, 3};
            // void old() { }
            void setup() {
              if (x) { while (y) { } }
              Serial.println("} not the end {");
            }
            void loop() {
              for (int i = 0; i < 3; i++) { }
              auto f = [](int a) { return a; };
            }
            int forward(int a);
            /* float gone() {
            } */
            static inline float
            readTemperature(int pin,
                            float offset) {
              char c = '{'; char d = '\'';
              return 1;
            }
            ISR(TIMER1_COMPA_vect) { ticks++; }
            """.trimIndent(),
        ),
    )

    @Test
    fun knowsClassesAndTheirMethods() = assertEquals(
        listOf(
            "1 Motor", "3 Motor::Motor(int pin)", "4 Motor::~Motor()", "5 Motor::speed()", "7 Motor::operator==(const Motor& o)", "8 Motor::Step", "10 Motor::now()",
            "12 Motor::stop(bool hard)", "13 Base", "14 biggest(T a, T b)", "16 call()", "17 Pair", "19 after()",
        ),
        names(
            """
            class Motor : public Base {
            public:
              explicit Motor(int pin) : _pin(pin), _speeds{1, 2} { begin(); }
              ~Motor() { }
              int speed() const override { return 1; }
              void later();
              bool operator==(const Motor& o) const { return true; }
              struct Step { int a; int b; };
            private:
              static Motor* now() { return 0; }
            };
            void Motor::stop(bool hard) { }
            struct Base { int x; };
            template <typename T> T biggest(T a, T b) { return a; }
            namespace deep { extern "C" {
              void call() { }
            struct Pair { int a; } pair = { 1 };
            } }
            void after() { }
            enum class Mode { On, Off };
            std::function<void(int)> f = [](int a) { };
            """.trimIndent(),
        ),
    )

    @Test
    fun rawStringsAndHalfWrittenCodeDoNoHarm() {
        assertEquals(
            listOf("4 loop()"),
            names("const char page[] = R\"html(\n<script>function a() { if (\"x) {</script>\n)html\";\nvoid loop() { }\n"),
        )
        assertEquals(listOf("1 loop()"), names("void loop() { if ("))
        for (odd in listOf("{", "}", "}}}{(", "void (", "\"", "'", "R\"", "/*", "#", "()", "(){", "x::(){", "\\", "operator(){", "a:b{", "f(){}}g(){}")) names(odd)
    }

    @Test
    fun anyCutOfAFileIsRead() {
        val code = "class A : B {\n A() : x{1} { \"a\\\"{\"; }\n bool operator()(int a) { }\n};\nR\"(})\" void f(int (*g)(int)) { '}'; }\n"
        for (i in 0..code.length) names(code.take(i))
        assertTrue("5 f(int (*g)(int))" in names(code))
        assertTrue("3 A::operator()(int a)" in names(code))
    }

    @Test
    fun searchesAllFiles() {
        val hits = searchSketch(listOf("/s/a.ino" to "int led;\n  LED = led;\r\n", "/s/b.h" to "extern int LedPin;"), "led")
        assertEquals(
            listOf(
                SearchHit("/s/a.ino", 1, 5, "int led;", 4), SearchHit("/s/a.ino", 2, 3, "LED = led;", 0),
                SearchHit("/s/a.ino", 2, 9, "LED = led;", 6), SearchHit("/s/b.h", 1, 12, "extern int LedPin;", 11),
            ),
            hits,
        )
        assertEquals(emptyList<SearchHit>(), searchSketch(listOf("/s/a.ino" to "x"), ""))
        assertEquals(7, searchSketch(listOf("/s/a.ino" to "a".repeat(1000)), "a", limit = 7).size)
    }
}
