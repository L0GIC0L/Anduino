# Anduino

An Arduino IDE 2–style development environment for Android 17 (API 37), built with
Jetpack Compose and Material 3 / Material You. It compiles sketches **on the phone** with
the real Arduino toolchains, uploads over USB-OTG, and has a serial monitor and plotter.
Layouts adapt to phones, landscape, tablets and foldables (tabletop and book postures).

> **Status: first version.** The app builds, and the bootloader protocols are unit-tested
> against simulated ESP32 ROM and Optiboot bootloaders, but it has not been run on a
> physical phone yet. Expect rough edges on first install; the Settings screen has a
> Linux shell and a "repair" button for that reason.

## Arduino CLI or PlatformIO?

Anduino uses **arduino-cli** as its build engine.

| | arduino-cli | PlatformIO |
|---|---|---|
| What Arduino IDE 2 runs on | Yes, IDE 2 is a front end for it | No |
| Board Manager / Library Manager indexes | Native (every `package_*_index.json`, all ~7000 Arduino libraries) | Own registry; Arduino libraries mostly mirrored |
| ESP32 Arduino core 3.x | Official, released the same day by Espressif | Official platform stuck on core 2.x; 3.x only via the community "pioarduino" fork |
| Runtime needed on the device | One static Go binary | Python + pip + virtualenv |
| Linux ARM64 toolchains | Published by every major core (the same ones a Raspberry Pi uses) | Mostly published |

For the long term this choice does not limit what you can build: ESP32 Arduino core 3.x
is a layer on top of ESP-IDF 5, so FreeRTOS tasks, ESP-IDF drivers, `esp_*` APIs, Wi-Fi,
BLE, Matter, Zigbee, etc. are all callable from a sketch. The Linux environment inside
the app is ordinary Ubuntu, so a PlatformIO or plain ESP-IDF backend can be added later
without changing the rest of the app.

What comes next is in [ROADMAP.md](ROADMAP.md).

## How it works

```
┌──────────────────────── Android app (Kotlin, Compose, Material 3) ────────────────────────┐
│ Editor (sora-editor + VS Code C++ grammar) · Boards/Library managers · Sketchbook/Examples │
│ Serial Monitor + Plotter ◄── usb-serial-for-android ──► USB-OTG ──► board                 │
│ Native uploaders (Kotlin): ESP32 ROM bootloader (esptool protocol), AVR (three protocols) │
│                    │  runs, streams output                                                │
│                    ▼                                                                      │
│ libproot.so (Termux proot, shipped in the APK's native-library dir so it may be exec'd)   │
│   └── Ubuntu 24.04 arm64 rootfs (downloaded on first run, lives in the app's files dir)   │
│         └── arduino-cli ─► cores, gcc toolchains, esptool, python3 scripts, libraries     │
└───────────────────────────────────────────────────────────────────────────────────────────┘
```

* **Why proot:** apps targeting Android 10+ may not `exec()` files they downloaded (W^X).
  Files in the APK's native-library directory can be executed, so `proot` and its loader
  are shipped there as `lib*.so`. proot then *loads* the toolchain programs instead of
  exec'ing them, which Android allows. No root is required.
* **Why native uploaders:** Android does not expose `/dev/ttyUSB*` to apps; USB devices
  are only reachable through the `UsbManager` Java API. Instead of esptool/avrdude, the
  app speaks the bootloader protocols itself (`flash/EspLoader.kt` is a port of the parts
  of esptool 5.x used by `write-flash -z`, with its flasher stub and, where that does not run,
  with the ROM alone).
* **Compilation** is exactly `arduino-cli compile`, so build options, partition schemes,
  `build_opt.h`, libraries and examples behave as on a desktop.
* **Fast native compiler.** proot intercepts every file lookup; ESP32 builds search ~400
  include folders per header, which made each compiler run ~30x slower. So every build
  recipe (compile, preprocess, archive, link, esptool/objcopy, size and the core's
  bash/python hooks) is prefixed, via `platform.local.txt`,
  with a tiny relay (`native/run_client.c`). It hands each command to the app, which
  runs it *outside* proot through glibc's own loader shipped in the APK
  (`libanduino-ld.so`, allowed to exec) plus an exec shim (`native/exec_shim.c`) that
  routes the compiler's sub-processes the same way — the glibc counterpart of
  termux-exec's "system linker exec". Anything that can't run natively falls back to
  proot automatically (non-compiler steps that fail natively, and compilers killed by
  the system, are rerun under proot); only arduino-cli's own coordination stays in
  proot. Settings has a switch to turn it off.
  Android's seccomp filter kills programs that use system calls bionic doesn't (glibc's
  startup makes some), which proot would otherwise absorb. Native runs therefore go
  through `libanduino-trap.so` (`native/trap.c`), a tiny freestanding ptrace supervisor
  that does only that part of proot's job: a trapped call gets "not supported" (ENOSYS)
  and glibc carries on. Nothing else is intercepted, so it costs no measurable time.
  The shipped libc also has its `clone3` call disabled (`scripts/patch-glibc.py`, as
  Termux does for its glibc). `NativeExecTest` checks all of this under an Android-style
  seccomp filter.
  Toolchains are installed by arduino-cli under proot, whose link2symlink extension turns
  hard links (`xtensa-esp-elf-g++` = `xtensa-esp-elf-c++`, `ld` = `ld.bfd`) into symlinks
  into `<rootfs>/.l2s` and hides them. The shim hides them the same way for native runs
  (`realpath` keeps the link's own name), so gcc finds `cc1plus` next to itself.
* Every build ends with a short report: how many steps ran natively or under proot, the
  time spent in each phase, and on failure the first error lines.

## Features

| Area | Status |
|---|---|
| Editor: C++ syntax highlighting, line numbers, bracket matching, undo/redo per tab, find & replace, find in all files of the sketch, a list of its functions, completion from the included libraries and the board's core (after a dot, the members of that object), fix indentation, symbol bar above the keyboard, autosave | Done |
| Multiple tabs (.ino/.h/.cpp), new/rename/delete sketch; open a whole sketch folder from phone storage (keeps secrets.h, src/); add a file from storage as a tab; open a single .ino or a ZIP | Done |
| Back up the whole sketchbook to a ZIP and restore it, share one sketch as a ZIP (secrets.h left out if wanted) | Done |
| Verify / Upload with streamed compiler output, cancel | Done |
| Board selector over all installed cores, board options (IDE "Tools" menu: CPU, flash, partition scheme, PSRAM, USB mode...) | Done |
| Boards Manager (install / update / remove / pick version, extra index URLs with presets) | Done |
| Library Manager (search the full Arduino index, install versions with dependencies, remove, add .ZIP) | Done |
| Examples from every installed library and the selected board's core | Done |
| Serial Monitor (baud, line ending, timestamps, autoscroll, DTR/RTS, filter, messages sent before, log to a file) | Done |
| Crash decoder: when an ESP32 or ESP8266 crashes, its backtrace as functions and lines, with a tap to the line in the sketch | Done |
| Serial Plotter (IDE 2 format: `1 2 3`, `a:1,b:2`, up to 16 series, pause, window size, legend toggles, data as CSV) | Done |
| Upload: ESP32, S2, S3, C2, C3, C5, C6, C61, H2, P4 over USB-UART bridges (with Espressif's flasher stub, except P4) and native USB-Serial/JTAG; parts that have not changed are left alone; "Erase all flash" from the board's options; 1200 bps touch for TinyUSB boards | Done |
| Upload: AVR via STK500v1 (Uno, Nano, Pro Mini, Duemilanove), STK500v2 (Mega 2560, Mega ADK) and AVR109 (Leonardo, Micro, Pro Micro) | Done |
| Upload: ESP8266 (NodeMCU, D1 mini) at 115200 baud, checked by block checksums | Done |
| Errors of a failed build: a bar to step through them, a tap goes to the line, underlined in the editor, search for a missing library | Done |
| Upload: ESP32 over Wi-Fi (ArduinoOTA via arduino-cli/espota) | Done |
| Export compiled binary (share .merged.bin / .hex / .uf2) | Done |
| Adaptive layout: bottom bar / navigation rail; side-by-side panes in landscape and on tablets; editor above the hinge and monitor below in tabletop posture; panes on either side of a separating hinge | Done |
| Look: wallpaper colors (Material You), or eleven accents and any hue; light, dark and pure black; four palettes, contrast, corners, springy motion; settings with a search | Done |
| Foreground service so long installs survive backgrounding | Done |
| Code intelligence (clangd / arduino-language-server, go-to-definition, live errors) | Planned |
| Debugger (OpenOCD + GDB) | Planned |
| Upload: boards with a SAMD21 or SAMD51 (Zero through its native port, MKR, Nano 33 IoT, Adafruit, Seeed), over Arduino's SAM-BA boot loader | Done |
| Upload: Raspberry Pi Pico and other RP2040 and RP2350 boards, over the boot loader's own USB interface (PICOBOOT) | Done |
| Upload: STM32 boards (STM32duino), over the boot loader in their ROM: the upload methods "STM32CubeProgrammer (Serial)" and "(DFU)" | Done |
| Upload for STM32 through an ST-Link, or the HID and Maple boot loaders | Not planned yet; use "Export compiled binary" meanwhile |

Boards: **compiling** works for any core that publishes Linux ARM64 (aarch64) tools —
the same requirement as running Arduino IDE 2 on a 64-bit Raspberry Pi. Arduino AVR and
SAMD, ESP32, ESP8266, RP2040/RP2350 (Earle Philhower) and STM32duino all do.
**Uploading** from the phone is implemented for the ESP32 family, the ESP8266, the AVR
and SAMD boards of Arduino, the Raspberry Pi Pico and STM32 boards (see the table).

## Getting the APK

Download `anduino-(version).apk` from the [latest release](../../releases/latest).

For a test build: every push runs the **Android CI** GitHub Actions workflow, which runs the unit tests and
uploads `anduino-apks` (debug and release APK) as a build artifact. Download it from the
workflow run's page, unzip, and install the APK on the phone (allow "install unknown apps").

Test builds are signed with the public debug key committed at `app/debug.keystore`, so a new
one installs over the previous one and keeps the installed environment and cores. (APKs
from before 0.1.1 were signed with a throwaway CI key: uninstall that one once.) Releases have a
private key. To go from a test build to a release, uninstall the test build once; that deletes the
installed environment, cores and sketches kept inside the app.

## Building

Requirements: JDK 17+, Android SDK Platform 37 and Build-Tools (Android Studio installs
them), internet access for Gradle.

```bash
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # protocol, parser and screen tests; -Proborazzi.test.record=true writes pictures to app/src/test/screenshots
./gradlew assembleRelease        # R8-shrunk, signed with the debug key for side-loading
```

The prebuilt binaries in `app/src/main/jniLibs/` and the editor assets in
`app/src/main/assets/textmate/` are committed. They can be regenerated with
`scripts/fetch-proot.sh` (needs `patchelf`), `scripts/fetch-glibc.sh` (Ubuntu 24.04
glibc 2.39), `scripts/build-native.sh` (needs `gcc` and `gcc-aarch64-linux-gnu`) and
`scripts/fetch-editor-assets.sh`.
Supported device ABIs: `arm64-v8a` (phones, foldables) and `x86_64` (emulator).

### Releasing

Raise `versionCode` and `versionName` in `app/build.gradle.kts` and write what is new to
`fastlane/metadata/android/en-US/changelogs/(versionCode).txt`. Once that is merged into `main`, the workflow Release
tests, builds, signs and publishes it. Changes that leave the version alone release nothing. The secret `RELEASE_KEY`
holds the signing key in Base64. Without it, or with another key than the latest release has, nothing is published.

## First run

1. Install the APK and open Anduino. Setup downloads Ubuntu base 24.04 (~30 MB),
   python3 and CA certificates via apt, and arduino-cli, then the ESP32 core
   (~1.5 GB on disk; tick or untick it on the setup screen).
2. Pick a board (**Board** chip), plug the board in with a USB-OTG adapter, allow USB
   access, and press **Upload** (→). The first ESP32 build compiles the core and takes a
   few minutes; later builds are incremental.
3. If an upload can't connect, hold **BOOT**, tap **RESET**, release **BOOT** and retry.
4. If compiling fails with `...-g++ is not exist` (cores installed by 0.1.0), accept the
   repair prompt or use **Settings → Linux environment → Repair installed cores**.

## Project layout

```
app/src/main/java/com/l0gic0l/anduino/
  env/       proot runner, rootfs download/extract, first-run bootstrap
  cli/       arduino-cli wrapper and its JSON models
  flash/     ESP ROM-loader flasher, ESP8266 and AVR uploaders, Intel HEX, flash plan parsing
  usb/       USB serial enumeration, permission, transport
  serial/    serial monitor session, line assembly, plotter parser and data
  core/      preferences, console log, job manager, compile/upload orchestration
  service/   foreground service for long jobs
  data/      the look: accent, palette, contrast, corners, motion
  ui/        Compose screens (code, sketchbook, serial, managers, settings, setup) and the shared theme and motion
app/src/test/  unit tests (simulated ESP, Uno, Mega and Leonardo bootloaders, parsers) and tests of the screens
```

## Licences

Anduino's own code is MIT (see `LICENSE`). Bundled third-party components:
proot (GPL-2.0, binaries from the Termux project, source: https://github.com/termux/proot),
glibc (LGPL-2.1, Ubuntu 24.04 `libc6` package, source: the Ubuntu `glibc` source package),
talloc (LGPL-3.0), libandroid-shmem (BSD-3-Clause), sora-editor (LGPL-2.1),
usb-serial-for-android (MIT), Espressif's flasher stubs (Apache-2.0 or MIT, source:
https://github.com/espressif/esp-flasher-stub), VS Code C++ grammar and Dark+/Light+ themes via
tm-grammars/tm-themes (MIT). Downloaded at runtime, not bundled: Ubuntu packages,
arduino-cli (GPL-3.0), board cores and libraries under their own licences.

## SmartDial

ESP32-S3 desk dial: AS5600 magnetic encoder, 3 buttons, 2.13" e-ink (GDEY0213B74),
USB HID (hi-res wheel, keyboard, media keys) and Home Assistant light/sensor control.

1. Copy `SmartDial/secrets.h.example` to `SmartDial/secrets.h` and fill it in.
2. Install libraries: **GxEPD2** (pulls in Adafruit GFX + BusIO).
3. Board settings are listed at the top of `SmartDial/SmartDial.ino`.
