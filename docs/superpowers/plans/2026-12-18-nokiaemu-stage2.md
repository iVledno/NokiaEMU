# nokiaemu Stage 2 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A Windows program that shows a realistic Nokia N95 8GB, runs the real firmware in the qembian engine inside WSL2, shows the phone's live screen in the drawn body and sends key presses to it.

**Architecture:** A Java 21 Swing app starts one long-lived `wsl.exe` child running `engine/launch.sh`, which starts qembian's QEMU headless with a VNC server (screen) and QMP over TCP (keys, control) on loopback ports. Everything phone-specific (artwork, key regions, key bindings, engine device id) is data in `phones/<id>/`.

**Tech Stack:** Java 21 (JDK only, no libraries), Swing/Java2D, own mini JSON parser and test runner; bash scripts for the engine side; SVG artwork rasterised to PNG at development time with headless Edge.

**Spec:** `docs/superpowers/specs/2026-12-17-nokia-n95-8gb-emulator-design.md`

Execution: native, in the designing session. The user asked on 2026-12-18 for the work to proceed without further questions and for the phone to look as realistic as possible, using reference photos as a guide for our own drawing.

## Global Constraints

- Java 21, no third-party libraries; `build.bat`, `run.bat`, `test.bat` at the repo root.
- No firmware, ROM images or screenshots of the firmware UI are committed.
- Artwork is our own drawing; reference photos are looked at, never copied in.
- Our code is MIT; patches to qembian keep qembian's licences.
- Engine: qembian commit `d9995d3577025f9ab23fe0af997dfc853050cdd0`, device id `nokia-n95-8gb-rm320@35.0.001-v05`, WSL distro `Ubuntu`, user `root`, checkout `/root/qembian`.
- Ports: VNC display 7 (TCP 5907), QMP TCP 4447, both from `phones/<id>/phone.json`.
- Closing the window sends QMP `quit` (power cut). Reset to factory deletes both drive images.

## Review Focus

1. Engine not installed / WSL missing: the window must say so in words, not hang black.
2. A port already in use (second copy started): clear message naming the port.
3. Engine dies mid-session (QEMU exits): status line shows it and the last log lines; Restart works.
4. Key held while the window loses focus: the key is released on the phone (no stuck keys).
5. Malformed or partial RFB/QMP data (connection cut mid-message): client reports disconnect, never spins or throws into the UI thread.

## File Structure

```
build.bat  run.bat  test.bat  README.md  LICENSE
app/src/nokiaemu/
  Main.java                 entry: load profile, open window
  util/Json.java            parse(String) -> Object (Map/List/String/Double/Boolean/null); quote(String)
  qmp/QmpClient.java        connect(host,port); keyDown(q); keyUp(q); tap(q); quit(); isRunning(); close()
  rfb/RfbClient.java        connect(host,port, FrameListener); frame(): BufferedImage; close()
  profile/PhoneProfile.java load(Path dir): id, name, screen rect, states, keys, ports, engine device
  profile/KeyDef.java       name, qcode, shape (rect/ellipse in art units), states it is visible in, pcKeys
  engine/EngineProcess.java start(profile, logSink); stop(); factoryReset(); isAlive(); lastLogLines()
  ui/PhoneView.java         paints artwork + screen + pressed keys; mouse -> key down/up; rotation
  ui/PhoneFrame.java        JFrame, menu bar, status line, keyboard mapping, lifecycle
app/test/nokiaemu/
  TestMain.java             tiny runner: finds static void test*() in listed classes
  JsonTest.java  QmpClientTest.java  RfbClientTest.java  PhoneProfileTest.java  KeyHitTest.java
phones/n95-8gb/
  phone.json  art/body.svg  art/*.png (generated, committed: our own drawing)
engine/
  launch.sh   run inside WSL: ensure drives, exec qembian run-modern.sh headless + vnc + qmp
  setup.sh    run inside WSL once: packages, qembian at pinned commit, patches, firmware import, build
  patches/*.patch  the two local qembian fixes
  render-art.bat   SVG -> PNG via headless Edge
```

---

### Task 1: Engine scripts

**Files:** Create `engine/launch.sh`, `engine/setup.sh`, `engine/patches/0001-mmd-skip-existing.patch`, `engine/patches/0002-no-userns-for-root.patch`.

**Interfaces — Produces:** `launch.sh DEVICE_ID VNC_DISPLAY QMP_PORT [--reset]` (run via `wsl.exe -d Ubuntu -u root -- bash -s < launch.sh` is not possible with args, so the app copies it with `wsl.exe ... -- bash -c 'cat > /root/.nokiaemu/launch.sh'` and runs it). Drives live in `/root/.nokiaemu/<DEVICE_ID>/drives/`. Prints `NOKIAEMU: starting`, then QEMU output; exits non-zero with `NOKIAEMU-ERROR: <reason>` when the engine checkout or ROM is missing.

- [ ] Write `launch.sh`: check `/root/qembian` and the composed ROM (`tools/device.py paths` rom_dir + `hybrid.img`), create missing drives with `tools/device.py drive-image --kind nvmem|nvmem2`, `--reset` deletes them first, then `exec scripts/run-modern.sh --name nokiaemu --nvmem .. --nvmem2 .. --serial-log .. --dtb .. ROM -vnc 127.0.0.1:N -qmp tcp:127.0.0.1:P,server=on,wait=off -audiodev none,id=snd0 -machine audiodev=snd0 -global syborg-gl.backend=off`.
- [ ] Verify from Windows: start it, `RFB 003.008` on 5907 and the QMP greeting on 4447 (fall back to `0.0.0.0` only if loopback is not forwarded, and record which).
- [ ] Export the two local qembian changes as patches; write `setup.sh` (idempotent, each step skipped when already done) following the stage 1 result section of the spec.
- [ ] Commit.

### Task 2: Json, QMP client, RFB client (with tests)

**Interfaces — Produces:**
- `Json.parse(String): Object`, `Json.quote(String): String`; throws `IllegalArgumentException` on bad input.
- `QmpClient(String host, int port)`; `void connect() throws IOException` (reads greeting, sends `qmp_capabilities`); `void keyDown(String qcode)`, `void keyUp(String qcode)` using `input-send-event` with `{"type":"key","data":{"down":B,"key":{"type":"qcode","data":Q}}}`; `void quit()`; `boolean isRunning()` (`query-status`); `void close()`. All methods throw `IOException` on a dead link.
- `RfbClient(String host, int port, Runnable onFrame, Consumer<String> onClosed)`; `void connect() throws IOException` (RFB 3.8, security None, 32-bit true colour little-endian, encodings Raw + DesktopSize); `BufferedImage frame()` (never null after connect); `void close()`.

- [ ] Tests first (`JsonTest`, `QmpClientTest` against an in-process fake server that records lines, `RfbClientTest` against a fake server sending a 4x2 raw update and then cutting the link mid-rectangle): assert parsed values, exact JSON sent for `keyDown("f5")`, pixel colours of the decoded frame, and that `onClosed` fires once on the cut.
- [ ] Implement, run `test.bat`, commit.

### Task 3: Phone profile and key hit-testing (with tests)

**Interfaces — Produces:**
- `PhoneProfile.load(Path dir)`; fields `id`, `name`, `engineDevice`, `vncPort`, `qmpPort`, `artWidth`, `artHeight`, `Rectangle screen`, `List<State> states` (`name`, `image`, `rotation` 0/90/270, `enterKey` qcode or null), `List<KeyDef> keys`.
- `KeyDef`: `name`, `qcode`, `shape` (`rect` or `ellipse`, x,y,w,h in art units), `Set<String> states`, `List<String> pcKeys` (Java `KeyEvent` VK names).
- `KeyDef PhoneProfile.keyAt(String state, double artX, double artY)`; `KeyDef PhoneProfile.keyForPc(int vk)`.

- [ ] Tests: load a small fixture profile; `keyAt` inside/outside/edge, hidden-in-state key not hit; `keyForPc(VK_F5)`; missing file and missing field give `IllegalArgumentException` naming the field.
- [ ] Implement, test, commit.

### Task 4: Artwork and the N95 8GB profile

- [ ] Draw `phones/n95-8gb/art/body.svg` (our own drawing, guided by reference photos): glossy black face, earpiece, front camera, light sensor, screen bezel, wordmark, key pod (two softkeys, menu, multimedia, call, end, C, pencil, chrome-ringed navigation pad), sides; a slide-out keypad section; a media-key strip for the landscape slide. Layers toggled by CSS class so one file renders the three states.
- [ ] `engine/render-art.bat`: headless Edge renders `closed.png`, `keypad.png`, `media.png` at 3x with transparent background.
- [ ] Write `phone.json` with every key from qembian's N95 key table that has a place on the body, hit regions matching the drawing, PC-key bindings from the spec.
- [ ] Extend `PhoneProfileTest`: the real profile loads, every key region lies inside the art bounds, no two keys visible in the same state overlap.
- [ ] Commit.

### Task 5: Engine process, window and input

- [ ] `EngineProcess`: installs `launch.sh` into WSL, starts the long-lived `wsl.exe` child, collects output (ring buffer of 200 lines), detects `NOKIAEMU-ERROR:`, `stop()` kills the child, `factoryReset()` restarts with `--reset`.
- [ ] `PhoneView`: paints state image scaled by zoom, live frame into the screen rect, pressed-key highlight; applies state rotation; mouse press/release -> key down/up; releases all keys on focus loss.
- [ ] `PhoneFrame`: menu bar (Phone: Restart, Reset to factory, Exit; View: zoom 1x/1.5x/2x/3x, Close slide, Open keypad, Landscape; Tools: Screenshot, Open screenshots folder; Help: Keys), status line, PC keyboard mapping, connect-with-retry loop (VNC + QMP, 90 s budget, then an error panel with the last log lines), window close -> QMP `quit` then stop.
- [ ] `build.bat`, `run.bat`, `test.bat`.
- [ ] Manual + scripted smoke: start, wait for a non-blank frame, tap `f8`, frame changes; screenshot the window and compare with the reference photo by eye.
- [ ] Commit.

### Task 6: Sound check, README, licence

- [ ] Try `-audiodev pa` through WSLg; keep it only if the phone's audio is audible and stable, otherwise leave `none` and say so.
- [ ] `README.md` (what it is, requirements, one-time setup, run, keys, what does not work), `LICENSE` (MIT, with the note about qembian patches).
- [ ] Fresh-eyes review of the whole change, fix findings, commit.
