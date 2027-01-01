# Roadmap

What is planned for Anduino, in the order it is likely to come. Each step is a small release. The order changes when
something turns out to be slow, ugly or wrong on a real phone.

## Done

- **0.14.0** Upload to STM32 boards over their built-in boot loader, with a serial adapter or the board's own USB.
- **0.13.0** Upload to boards with a SAMD21 or SAMD51: Zero, MKR, Nano 33 IoT, and those of Adafruit and Seeed.
- **0.12.0** Faster ESP32 uploads with Espressif's flasher stub, and "Erase all flash".
- **0.11.0** Completion from the libraries a sketch includes and from the board's core, and "Fix indentation".
- **0.10.0** Search in all files of a sketch, and a list of its functions.
- **0.9.0** Back up the whole sketchbook to a file and restore it, share a sketch as a ZIP, open a ZIP.
- **0.8.0** Upload to the Raspberry Pi Pico and other boards with an RP2040 or RP2350.
- **0.7.0** Crash decoder: when an ESP32 or ESP8266 crashes, see which line did it, and go there.
- **0.6.0** Save or share the serial log and the plotter's data, filter the monitor, send earlier messages again.
- **0.5.0** Upload to the Mega 2560, Leonardo, Micro and ESP8266. Errors of a failed build lead to their lines.

## Next

- The flasher stub for the ESP8266 and the ESP32-P4 too.

## Later

- Code intelligence with `clangd`: go to a definition, errors while typing.

## Maybe

- A debugger for boards with USB-JTAG (OpenOCD and GDB).
- PlatformIO or plain ESP-IDF projects in the same Linux environment.

## Needs a real board

The uploaders are tested against simulated bootloaders. Reports on how they do with real boards help most, above all for
the Mega, the Leonardo, the ESP8266, the Raspberry Pi Pico, the SAMD and the STM32 boards.
