package com.l0gic0l.anduino.ui

import com.l0gic0l.anduino.AppContainer
import com.l0gic0l.anduino.serial.SerialMonitor
import java.io.File
import java.util.Locale
import kotlin.math.sin

/** Made-up sketches, a chosen board and an installed environment, as far as the screens can tell. */
fun writeSample(c: AppContainer) {
    val day = 86_400_000L
    listOf("SmartDial" to 0L, "Blink" to 2L, "WeatherStation" to 9L, "PlantWatering" to 30L).forEach { (name, age) ->
        val dir = File(c.sketches.sketchbook, name).apply { mkdirs() }
        File(dir, "$name.ino").apply {
            writeText("// $name\n#include <Wire.h>\n\nconst int LED = 13;\n\nvoid setup() {\n  pinMode(LED, OUTPUT);\n  Serial.begin(115200);\n}\n\nvoid loop() {\n  digitalWrite(LED, HIGH);\n  delay(500);\n  digitalWrite(LED, LOW);\n  delay(500);\n}\n")
            setLastModified(1_798_000_000_000L - age * day)
        }
        File(dir, "config.h").apply { writeText("#pragma once\n"); setLastModified(1_798_000_000_000L - age * day) }
    }
    c.prefs.lastSketch.set(File(c.sketches.sketchbook, "SmartDial").path)
    c.prefs.boardName.set("ESP32 Dev Module")
    c.prefs.fqbn.set("esp32:esp32:esp32")
    c.envReady.value = true
}

/** As if a board had sent these readings. */
fun receiveReadings(monitor: SerialMonitor) {
    val text = (0 until 120).joinToString("") { "temp:%.2f,hum:%.2f\n".format(Locale.US, 22 + 3 * sin(it / 9.0), 45 + 8 * sin(it / 14.0 + 1)) }
    SerialMonitor::class.java.getDeclaredMethod("onData", ByteArray::class.java).apply { isAccessible = true }.invoke(monitor, text.toByteArray())
}
