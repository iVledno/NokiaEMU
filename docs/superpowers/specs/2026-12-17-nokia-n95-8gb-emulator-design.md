# Nokia emulator — N95 8GB (RM-320) first: design

Date: 2026-12-17. Status: approach approved; stage 1 done; stage 2 written 2026-12-18 and awaiting approval.

## Intent

Run the real Nokia N95 8GB software (home screen, menu, built-in apps) in a window on a
Windows 11 PC, the way mib2emu runs the real MIB2 interface: the phone's own code runs, and the
hardware underneath is faked. Other Nokia models follow later as profiles of the same program.

## Goals

- The phone's real firmware boots to its real home screen (Active Standby) and menus work.
- A Windows program shaped like the N95 8GB: 240x320 screen, clickable keypad, two-way slider,
  PC keyboard mapping, screenshots.
- The user supplies their own firmware files; none are shipped.
- Adding another Nokia model later is a new profile, not a rewrite.

## Non-goals (for now)

- Real calls/SMS over a real network, camera, GPS, Bluetooth, WLAN.
- Running on anything but Windows 11 x64.
- Speed or polish beyond "usable".

## Anti-goals

- A look-alike that imitates the UI without running the firmware.
- Shipping Nokia firmware, SDK files, or anything else we may not redistribute.

## Constraints

- Firmware on hand: RM-320 v20, v30, v31 (`.rar`, v31 has `.vpl`), v30 and v35 as `.exe`
  installers (not opened). v31 is verified unencrypted and fully parseable.
- The PC: Windows 11 Pro, 16 GB RAM, about 50 GB free on C:, WSL not installed, no C/C++ or Rust
  toolchain, Node 24 and Python 3.15 (`py`) present.
- Licences: the result builds on open source and stays open source under compatible terms
  (qembian: MIT with EPL-1.0 and GPL-2.0-or-later parts; QEMU: GPL-2.0-or-later). The mib2emu
  "do not modify or sell" licence cannot be used here. Decided by the user on 2026-12-17.

## Approaches considered

1. **Build on qembian (chosen).** qembian runs the phone's own user-side ROM on an open-source
   EKA2 kernel inside QEMU; the N95 8GB is its reference device and it reports booting to the
   home screen with menus, apps, host-GPU graphics and partial audio. Fastest route to the real
   UI. Costs: Linux x86-64 host only, about six weeks old, validated only on firmware 35.0.001
   (`.C0R` + `.v13`), needs containers and about 15 GB, licence terms above.
2. **Fork EKA2L1.** Native on Windows and knows RM-320, but it launches single apps through its
   own app list and does not boot the phone's own startup chain to the home screen; its
   developers declined that direction. GPL-3.0.
3. **All our own engine.** Own licence and native Windows, but an ARM emulator plus a replacement
   Symbian kernel side is many months before a home screen appears.
4. **Boot the phone's own kernel on emulated N95 hardware.** Rejected: no maintained OMAP2420
   model, undocumented chips, no known prior success.

The user picked approach 1 ("Build on open source").

## Stages

### Stage 1 — throwaway test

Get qembian running the N95 8GB under WSL2 on this PC, unchanged, to check its claims before
committing. Nothing from this stage is kept as product code. It answers:

- Does it build and boot to the home screen here? How long does a boot take, how fast is the UI?
- Which firmware works: only 35.0.001, or also v31?
- How does its window, input and screen output work, and what can an outside program drive
  (sydb, QEMU display/input, snapshots)?
- What is missing or broken on the N95 profile?

Firmware check (2026-12-17): the v35 installer unpacks to `roms/RM-320-v35-unpacked/app/`. Its
`RM-320_35.0.001_PR.C0R` has the exact SHA-256 qembian lists for its reference device. The
language file is `.v05`, not the `.v13` qembian was tested with, so the profile's language-file
check may need adjusting.

Needs from the user: permission to install WSL2 (admin, possibly a reboot), and the v35 firmware
unpacked from its installer.

#### Stage 1 result (2026-12-18): works

qembian (in `/root/qembian` inside WSL2 Ubuntu 26.04) boots the user's v35.0.001 firmware to the
real first-boot wizard, home screen and main menu, headless and in a WSLg window.

- Firmware profile added: `nokia-n95-8gb-rm320@35.0.001-v05` (core and ROFS1 hashes equal the
  reference; only the language pack differs).
- Boot to the first screen takes under a minute; the menu grid fills a few seconds after opening.
- Control surface an outside program can use: QEMU's QMP socket (`tools/qmp.py SOCK key NAME`,
  `screendump FILE.png`), 240x320 PNG frames, serial log. Key names are in
  `docs/devices/nokia-n95-8gb-rm320/n95-controls.md` (softkeys F5/F7, select F6, menu F8, slide
  F13/F14).
- Not available yet: qembian's `sydb` bridge (apps, files, UI-as-data) and host-GPU OpenGL ES need
  helper binaries built against Nokia's S60 3rd Edition FP1 SDK, which we do not have. The test
  ran with the software rasteriser and no sound.
- Local changes made to qembian to run under WSL as root: `mmd -D s` in `tools/device.py` (it
  prompted on `/dev/tty`), and no `--userns=keep-id` for root in `scripts/in-container.sh`
  (host PID/network sharing was refused). Also needed: `mtools`.
- WSL quirks: processes die when the launching `wsl.exe` exits, so long jobs need a long-lived
  `wsl.exe`; `$var` in a `wsl.exe -- bash -c '...'` line is expanded too early, so use script files.

### Stage 2 — our Windows program

Working name: **nokiaemu**. Status: written 2026-12-18, awaiting the user's approval.

#### What the user sees and does

Double-click `run.bat`. A window opens showing a drawn Nokia N95 8GB with a dark screen and a
status line ("Starting phone..."). Within about a minute the phone's own screen appears inside
the drawn body, live. The user clicks the drawn keys or uses the PC keyboard. Closing the window
shuts the phone down; the next start resumes the same phone (its C: and E: drives are kept).

```
+---------------------------+
|  +---------------------+  |   Menu bar:
|  |  live 240x320       |  |   Phone: Restart, Reset to factory, Exit
|  |  phone screen       |  |   View:  1x 2x 3x, Open/Close slide, Landscape
|  |  (integer-scaled)   |  |   Tools: Screenshot, Open screenshots folder
|  +---------------------+  |
|  [LSK] [menu] (dpad) [C] [RSK]
|  [call]             [end] |
|  ---- slide (click) ----  |   keypad shown when the slide is open
|   1 2 3 / 4 5 6 / 7 8 9 / * 0 #
+---------------------------+
```

Rules:

- Clicking a drawn key presses it for as long as the mouse button is held (long press works:
  holding Menu opens the task switcher).
- PC keyboard: arrows = navigation pad, Enter = select, F5/F7 or `[`/`]` = softkeys, F8 = menu,
  digits and `*` `#` = keypad, Backspace = C, F2/F3 = call/end, F4 = power. Shown in a Help entry.
- Slide: closed = portrait with keypad hidden; open down = keypad shown; "Landscape" = the media
  slide (the phone's UI rotates and the window rotates with it).
- Screenshot saves the phone screen (unscaled PNG) into a `screenshots` folder next to the app.
- If the engine is not installed, cannot start, or dies, the window says so in plain words with
  the last lines of the engine log; it never just hangs on a black screen.

#### How it is built (the user chose Java; the rest are the designer's calls)

- **Language and UI: Java 21 + Swing**, no third-party libraries, plain `build.bat` / `run.bat`
  like mib2emu. Chosen by the user on 2026-12-18 over Electron (rejected: 150 MB runtime and npm
  for looks we can reach in Swing).
- **Engine process:** the app starts one long-lived `wsl.exe -d Ubuntu -u root -- <launch script>`
  child and keeps it for the phone's lifetime (WSL kills the engine if that process exits). The
  launch script lives in the repo, is installed into WSL by the setup step, and runs qembian's
  `scripts/run-modern.sh` headless with persistent drive images.
- **Screen:** QEMU's built-in VNC server (`-vnc`), read by a small RFB client in the app (raw
  encoding is enough at 240x320). Verified 2026-12-18: Windows reaches it on `127.0.0.1`.
- **Keys and control:** QEMU's QMP over TCP (`-qmp tcp:...`): key down/up with
  `input-send-event`, `quit` for shutdown, `query-status` for health. Verified reachable from
  Windows the same day. Key names come from qembian's N95 key table.
- **Ports:** two fixed local ports from a config file, bound to loopback where WSL forwarding
  allows it; the app reports a clear error if a port is taken.
- **Phone profiles:** each phone is a folder (`phones/n95-8gb/`) with a profile file (engine
  device id, screen size, key list with hit regions and PC-key bindings, slide states) and our own
  body artwork. The app has no N95-specific code outside that folder. Artwork is drawn by us;
  no Nokia photos or logos copied from the firmware.
- **Engine setup:** a script in the repo (`engine/setup`) reproduces stage 1 inside WSL: install
  packages, fetch qembian at a pinned commit, apply our two small patches, import the user's
  firmware folder, add the firmware profile, build. It is run once, by hand, from a documented
  command; it is not part of the window in this version. The stage 1 checkout at `/root/qembian`
  is throwaway and is not what the product depends on.
- **Repository layout:** `app/` (Java source and tests), `phones/` (profiles), `engine/` (setup
  and launch scripts, patches), `docs/`. No firmware, ROM images or screenshots of the firmware
  UI are committed.
- **Licence:** our own code MIT; patches to qembian carry qembian's licences. (Designer's call;
  the user only required that it stay open source.)
- **Tests:** unit tests for the RFB decoder, the QMP client (against a fake server) and profile
  loading; one end-to-end smoke test that starts the engine, waits for a non-blank frame, presses
  a key and checks the screen changed.

#### Calls made after the reviewer check (designer's calls)

- **Closing the window is a power cut.** Close, Restart and Exit send QMP `quit`; there is no
  clean guest shutdown in this version. A real phone survives battery pulls, and "Reset to
  factory" recovers a damaged drive. Reset to factory wipes both C: and E:.
- **The keypad slide is cosmetic.** Opening it only shows the drawn keypad; the phone is not told.
  Only the media slide (landscape) reaches the phone, because that is what the engine supports.
- **Engine gaps:** when qembian lacks something, a small patch kept in `engine/` is fine (the
  launch needs one for VNC and QMP over TCP); anything larger is dropped from this version and
  listed in the README.
- **Tests use no JUnit:** a small test runner of our own, run from `build.bat`.
- **Who it is for (open, asked of the user):** assumed this PC first, with setup written so
  another person could follow it by hand; a one-click setup with its own WSL distro is stage 3.

#### Not in this version

- Sound, and OpenGL ES on the host GPU. Both depend on qembian helper binaries that need Nokia's
  S60 3rd Edition FP1 SDK, which we do not have. Early in the build, test whether the phone's own
  audio reaches Windows through WSLg's PulseAudio without those helpers; if it does, turn it on,
  otherwise leave it for later and say so in the README.
- Firmware import and engine setup from inside the window.
- Installing apps (.sis), file transfer, SIM/network, camera.
- Any phone other than the N95 8GB (the profile format must allow them, nothing more).

### Stage 3 — later

Replace the WSL2 dependency with a native Windows build of the engine; add further Nokia models
as profiles; setup from inside the window; sound and 3D once the SDK question is solved.

## Left to the builder

Class structure, the profile file format, how the body is drawn (image asset or Java2D), window
chrome details, exact port numbers, how the smoke test is run, and the setup script's internals,
all within the rules above.
