package com.l0gic0l.anduino.core

import org.junit.Assert.assertEquals
import org.junit.Test

class IndentTest {
    private val tidy = """
        #include <Wire.h>
        /*
          A sketch.
            Its picture
        */
        const char page[] = R"(
        {
              "a": 1   
          }
        )";
        enum Mode { IDLE,
          RUN };
        int pins[] = {
          1, 2,
          3
        };
        struct Knob {
          int pin;  // where it is
          Knob(int p)
            : pin(p) {}
        private:
          int last = 0;
        };
        template <typename T>
        T twice(T x) {
          return x * 2;
        }

        void setup()
        {
          Serial.begin(115200);
          if (a)
            b();
          else if (c &&
                   d)
            e();
          else
            for (int i = 0; i < 3; i++)
              f(i);
          int sum = 1 +
            2;
          server.on("/", []() {
            server.send(200, "text/plain",
                        "{");
          });
          server.on(
            "/b",
            handle
          );
        }

        static void
        draw(int x,
             int y) {
          switch (mode) {
            case IDLE:
              x++;
              break;
            case RUN: {
              y++;
              break;
            }
            default:
              return;
          }
        #ifdef DEBUG
          Serial.println("x {");
        #endif
          do {
            x--;
          } while (x);
          while (y) y--;
        }
    """.trimIndent() + "\n"

    @Test
    fun tidyCodeStays() = assertEquals(tidy, indented(tidy))

    @Test
    fun untidyCodeIsPutInOrder() {
        // Every line pushed about, apart from the long string and the comment.
        val lines = tidy.lines()
        val messy = lines.mapIndexed { i, line -> if (i in 1..9 || line.isEmpty()) line else " ".repeat(i * 7 % 11) + line.trim() + if (i > 12) "  " else "" }.joinToString("\n")
        assertEquals(tidy, indented(messy))
    }

    @Test
    fun aCommentMovesAsOne() = assertEquals(
        "void f() {\n  /* one\n     two\n\n     three */\n  g();\n}",
        indented("void f() {\n/* one\n   two\n\n   three */\n      g();\n}"),
    )

    @Test
    fun aLevelCanBeWider() = assertEquals("void f() {\n    if (a) {\n        b();\n    }\n}", indented("void f() {\nif (a) {\nb();\n}\n}", 4))

    @Test
    fun brokenCodeIsNoTrouble() {
        for (code in listOf("", "}", ")))\n{", "\"abc", "/* open\n x", "{{{\n}}}}}\nint a;", "R\"(")) assertEquals(code.filterNot { it == ' ' }, indented(code).filterNot { it == ' ' })
    }
}
