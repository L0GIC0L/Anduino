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
    receive(monitor, text)
}

/** Stands in for proot, with an arduino-cli that has a few packages and libraries. */
val SAMPLE_CLI = """
#!/bin/sh
case "${'$'}*" in
*"core search"*|*"core list"*) cat <<'END'
{"platforms":[
{"id":"esp32:esp32","maintainer":"Espressif Systems","installed_version":"3.3.4","latest_version":"3.3.5","releases":{"3.3.4":{"name":"esp32","version":"3.3.4"},"3.3.5":{"name":"esp32","version":"3.3.5","boards":[{"name":"ESP32 Dev Module"},{"name":"ESP32S3 Dev Module"},{"name":"ESP32C3 Dev Module"},{"name":"Adafruit Feather ESP32"}]}}},
{"id":"arduino:avr","maintainer":"Arduino","latest_version":"1.8.6","releases":{"1.8.6":{"name":"Arduino AVR Boards","version":"1.8.6","boards":[{"name":"Arduino Uno"},{"name":"Arduino Nano"},{"name":"Arduino Mega"}]}}},
{"id":"rp2040:rp2040","maintainer":"Earle F. Philhower, III","latest_version":"5.4.3","releases":{"5.4.3":{"name":"Raspberry Pi Pico/RP2040/RP2350","version":"5.4.3","boards":[{"name":"Raspberry Pi Pico"},{"name":"Raspberry Pi Pico W"}]}}}]}
END
;;
*"lib list"*) cat <<'END'
{"installed_libraries":[
{"library":{"name":"Adafruit NeoPixel","author":"Adafruit","sentence":"Controls single-wire LED pixels (NeoPixel, WS2812, etc.) and strips.","version":"1.15.2","location":"user"}},
{"library":{"name":"PubSubClient","author":"Nick O'Leary","sentence":"A client library for MQTT messaging.","version":"2.8","location":"user"}},
{"library":{"name":"Wire","author":"Hristo Gochkov","sentence":"Communicates with I2C devices.","version":"3.3.4","location":"platform","container_platform":"esp32:esp32@3.3.4"}}]}
END
;;
*"lib examples"*) cat <<'END'
{"examples":[
{"library":{"name":"Adafruit NeoPixel","install_dir":"/lib/Adafruit_NeoPixel"},"examples":["/lib/Adafruit_NeoPixel/examples/buttoncycler","/lib/Adafruit_NeoPixel/examples/simple","/lib/Adafruit_NeoPixel/examples/strandtest"]},
{"library":{"name":"PubSubClient","install_dir":"/lib/PubSubClient"},"examples":["/lib/PubSubClient/examples/mqtt_basic"]}]}
END
;;
*" compile "*) for a; do case "${'$'}a" in */SmartDial) last="${'$'}a" ;; esac; done
echo 'Compiling sketch...'
echo "${'$'}last/SmartDial.ino:7:11: error: 'LEDD' was not declared in this scope" >&2
echo "${'$'}last/SmartDial.ino:13:13: error: expected ';' before 'delay'" >&2
exit 1 ;;
*) echo '{}' ;;
esac
""".trimStart()

/** As if a board had sent [text]. */
fun receive(monitor: SerialMonitor, text: String) {
    SerialMonitor::class.java.getDeclaredMethod("onData", ByteArray::class.java).apply { isAccessible = true }.invoke(monitor, text.toByteArray())
}
