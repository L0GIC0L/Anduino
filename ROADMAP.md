# Roadmap

What is planned for Anduino, in the order it is likely to come. Each step is a small release. The order changes when
something turns out to be slow, ugly or wrong on a real phone.

## Done

- **0.5.0** Upload to the Mega 2560, Leonardo, Micro and ESP8266. Errors of a failed build lead to their lines.

## Next

- **Serial log and data:** save or share what the monitor received, the plotter's data as CSV, a filter for the
  monitor, and the messages sent before, to send again.
- **Crash decoder:** when an ESP32 or ESP8266 crashes, turn the addresses of its backtrace into functions and lines,
  with the `addr2line` of the installed toolchain and the last build.
- **Raspberry Pi Pico:** copy the UF2 file to the board's drive.

## Later

- Sketches: back up the sketchbook to a file and restore it, share a sketch as a ZIP, search in all files of a sketch.
- Code editing: completion from the libraries a sketch includes, a list of the functions in a file, and formatting.
- Faster ESP32 uploads, and "Erase all flash".
- Upload to SAMD boards (Zero, MKR) and STM32.
- Code intelligence with `clangd`: go to a definition, errors while typing.

## Maybe

- A debugger for boards with USB-JTAG (OpenOCD and GDB).
- PlatformIO or plain ESP-IDF projects in the same Linux environment.

## Needs a real board

The uploaders are tested against simulated bootloaders. Reports on how they do with real boards help most, above all for
the Mega, the Leonardo and the ESP8266.
