# Nokia Emulator

**Version 1.1** (30 December 2026)

Runs the **real firmware** of a Nokia phone on a Windows 11 PC, inside a window that is a picture of the
phone with keys you can click. Ten phones are in the list:

| Phone | Software | State |
|---|---|---|
| **Nokia N95 8GB** (RM-320) | 35.0.001, S60 3rd Edition FP1 | the most complete: the tables below are this phone |
| **Nokia 5800 XpressMusic** (RM-356) | 31.0.101, S60 5th Edition (touch) | [its own section](#nokia-5800-xpressmusic) |
| **Nokia N82** (RM-313) | 31.0.016, S60 3rd Edition FP1 | [its own section](#nokia-n82) |
| **Nokia 6124 classic** (software of the 6121 classic, RM-308) | 05.11, S60 3rd Edition FP1 | [its own section](#nokia-6124-classic) |
| **Nokia 6210 Navigator** (RM-367) | 05.501, S60 3rd Edition FP2 | [its own section](#nokia-6210-navigator) |
| **Nokia N79** (RM-348) | 30.019, S60 3rd Edition FP2 | [its own section](#nokia-n79) |
| **Nokia N86 8MP** (RM-484) | 20.115, S60 3rd Edition FP2 | [its own section](#nokia-n86-8mp) |
| **Nokia E71** (RM-346) | 200.21.118, S60 3rd Edition FP1 | [its own section](#nokia-e71) |
| **Nokia N73** (RM-133) | 4.0839.42.2.1, S60 3rd Edition | [its own section](#nokia-n73) |
| **Nokia E61** (RM-89) | 3.0633.09.04, S60 3rd Edition | [its own section](#nokia-e61) |

More phones can be added as folders under `phones/`.

All ten are in the list from the start. **Before a phone can be switched on it needs its firmware**, which is not in this
repository or in the download: drop your own files into the folder `roms` and press **Import firmware** at the phone (see
*Import firmware*). The photographs of the phones are not here either: without one, a phone
is only its screen in a plain window, and you press its keys on the PC keyboard (see *Phones and skins*).

The emulation itself is done by the open-source engine [qembian](https://github.com/emgfc/qembian)
(QEMU with a Symbian board), which runs in WSL2. This project is the Windows front end: the phone
window, the keys, the controls and the scripts that install and start the engine.

## What works

This table is the Nokia N95 8GB.

| | |
|---|---|
| Phone software | boots to the home screen, menus and built-in apps run |
| Keys | every key in the picture can be clicked; all keys are on the PC keyboard too |
| Typing | letters and punctuation typed on the PC go into the open text box; Ctrl+V types the clipboard (see *Typing*) |
| Slide | closed, keypad open, and landscape (media slide) |
| SIM card | in or out, with a network name of your choice. The card sits under the battery, as on the real phone: the switch in Controls offers to take the battery out, change the card and start the phone again in one step (or to leave it for the next start) |
| Battery and charger | level 0–100 % and charger in/out, while the phone runs |
| Calls | dial on the phone and the other side answers; *Call the phone* in Controls rings it from any number; answer, hold and hang up on either side. The caller hears the ringing tone |
| Sound in calls | the other side's voice, played by the PC in place of the network once the call connects: a sentence you type in Controls, spoken by Windows' own voice (again with *Say it*). Optionally your microphone is recorded during the call to `phone-files/calls`. Switch it off in Controls – Calls |
| Internet | the phone's browser and apps go online through the PC's connection (mobile data, needs the SIM in and an access point, see below) |
| Files from the PC | pictures, music, videos and other files put in `phone-files/to-phone` are copied to the phone's mass memory at its next start; the phone's own folders are copied out to `phone-files/from-phone` (menu: *Files for the phone...*) |
| Camera | the phone's own Camera app: viewfinder, settings and taking photos (PC key C, or hold it on the home screen to open the camera). It sees a drawn landscape, or the newest picture you put in `phone-files/camera` (applies when the phone restarts). Photos land in the phone's Gallery and, at the next start, in `phone-files/from-phone/Images`. Video mode records clips too (640×480 MP4 down to 176×144 3GP, made by the phone's own encoder, without sound): they are saved in the Gallery and copied to `phone-files/from-phone/Videos`. *Options → Use secondary camera* switches to the front camera (portrait, mirrored, 320×240 photos and small clips); it sees the newest picture in `phone-files/camera-front`, or the main camera's picture when that folder is empty. **Live webcam:** Controls – Camera – *The phone's camera sees this PC's webcam, live* (see below) |
| Incoming text message | any sender and text, while the phone runs |
| Sound | ringtones and other phone sounds play on the PC |
| GPS | the phone's own GPS receiver has a fix at a place you choose (Controls – GPS position, applies when the phone restarts): coordinates, altitude and satellite signal bars in Tools – Connectivity – GPS data, and for any app that asks the phone where it is. The position stands still |
| Maps and 3D | the Maps application opens (globe, map view, jump to the GPS position); the phone's 3D chip (PowerVR MBX) is stood in for: the phone's OpenGL ES calls are drawn by the emulator on the PC, so the Multimedia menu's wheel turns at about 17 pictures a second (3 to 4 when the phone draws it itself). `NOKIAEMU_GL=off` in WSL switches that off. Nokia's map servers are long gone, so answer "No" to going online: only the built-in globe is there |
| Bluetooth | switches on (Tools – Bluetooth; the first time the phone asks you to give it a name). A search finds one virtual device, a computer called "My PC", which pairs with any passcode and then stays in Paired devices. Files the phone sends to it (for example Gallery – Options – Send – Via Bluetooth) appear in `phone-files/bluetooth` straight away, while the phone runs. A file you put in `phone-files/bluetooth-send` is sent to the phone while its Bluetooth is on: the phone asks "Receive message via Bluetooth from My PC?" and puts it in the Messaging inbox |
| WLAN | the phone's own WLAN software works: it searches (select the *WLAN* line on the home screen), finds two virtual networks, "Nokia Emulator" (open) and "Nokia Emulator WPA2" (key `nokiaemu`), connects, and the browser and other apps go online through the PC's connection, with no SIM needed. The networks are listed in `phone-files/wlan-networks.json`, which you can edit (name, open or WPA2, key, signal strength); changes apply at the phone's next search. *Controls → WLAN → Show the WLAN networks around this PC* adds the networks Windows sees (real names and signal, 2.4 GHz only, as the N95's radio): they are copies that go online through the PC, and a protected one opens with the key set in Controls, not its real key – keys stored in Windows are never read. Windows lists networks only when its Location services are on |
| FM radio | the phone's own Radio application (Visual Radio) works against a virtual tuner: choose the region *Other* at the first start, then the search buttons find the next station, and *Options – Save station* keeps it. The stations are yours to choose: `phone-files/radio-stations.txt`, one a line as "91.3 any name" (MHz), read when the phone starts; without it seven built-in stations from 88.5 to 106.7 MHz. A station plays a sound file of yours (see *Sound for the radio*; engine patches 0029 and 0047) |
| TV-out | *TV-out window* in the phone's right-click menu opens a "television": the phone's screen large on black, turning with the phone (the landscape slide position fills it). Double-click or F11 for full screen, R turns the picture by hand (the Camera draws sideways on an upright phone). The picture is taken on the PC side: the phone is not told a cable is in, so its *TV-out* settings (PAL/NTSC, aspect) change nothing |
| Power key | F4: a short press opens the phone's own list (*Switch off!* and the profiles); *Switch off!* shuts the phone down |
| Clock | can be set to the PC's date and time |
| Phone state | kept between runs; can be saved, restored and reset to factory |
| Screenshots | Ctrl+S saves the phone's screen as a PNG in `screenshots/` |

## The PC's webcam as the phone's camera

Controls – **Camera** – tick *The phone's camera sees this PC's webcam, live* and choose the webcam. The
viewfinder of the phone's Camera then moves with the webcam (about eight pictures a second, 320×240
stretched to the viewfinder), and a photo is what the webcam saw at that moment, at the size the Camera
is set to (the webcam's 640×480 made larger). Both cameras of the phone show the webcam. Untick the box
and the webcam is released at once (its light goes out); the camera shows its still picture again the next
time Camera is opened. The setting is remembered: with the box ticked, the webcam starts with the phone.

- **Needs ffmpeg** on this PC (`winget install Gyan.FFmpeg`): Java cannot read a camera, ffmpeg does it.
- **The first time, restart the phone once**: the place for the live picture is put on the phone's memory
  (E:, about 5 MB in `System\Data\n95cam`) when it starts. A phone started before this was added says
  "this phone has no place for a live picture yet".
- Works on every phone with a camera: seen on the N95 8GB, N82, 5800, E71, 6124 classic, N73, N79, N86 and 6210
  Navigator (viewfinder).
- Needs engine patch 0036 (run `engine\setup.sh` again: it rebuilds the phone images).

How it works: a running phone has its memory open, so no file can be copied to it. `engine/camlive.py`
(in WSL) finds where the live picture's files lie inside the memory image and writes each new picture
straight into those places; the phone's camera looks at a counter in the file with every frame. If the
files move or vanish (the memory was formatted), the writer stops by itself.

Checked on test engines with a moving test pattern in place of a real webcam (the real webcam was not
switched on for the check): N95 8GB viewfinder followed the pattern's seconds counter and the photo
showed the pattern; the 5800's viewfinder followed it too, there through the app's own webcam code. The N73, N82, E71, 6124, N79 and N86 were tried the same way later.

## Sound for the radio

A station is silent until you give it a sound file. Put the file into the folder `radio` beside the phone's
`radio-stations.txt` (N95 8GB: `phone-files/radio`, the others `phone-files/<phone>/radio`) and add its name to the
station's line, then restart the phone:

    91.3 Rock | rock.mp3

- MP3, AAC (`.aac`) and WAV files; M4A, OGG and FLAC are not read. At most 32 stations. Only the file's name counts.
- The file plays over and over while the radio is on that station, follows the phone's volume and mute, stops while a call
  rings or runs, and comes back after it.
- Works on all nine phones with a radio (engine patch 0047; the E61 has none).

## Microphone

*Controls – Sound and clock – The phone's recorders hear this PC's microphone* (off at first; restart the phone after
switching it) is for *Voice recorder* and for the sound of video clips. Off, they record silence. The microphone is opened
only while the phone records. Calls do not use this switch: they have their own in *Controls – Calls*.

- Voice recorder: N95 8GB, N82, 5800, E71, 6124 classic, 6210 Navigator, N79, N86. Clips: the same without the N95 8GB and N82.
- Checked with a generated test tone. The PC's real microphone was not switched on for the check.
- Clips of the N79, N86, 5800 and 6210 Navigator come out twice as loud as what went in: speak softly or turn the microphone down in Windows.
- A recording can be paused and continued, and picture and sound of a clip are equally long. On a very busy PC a clip of the
  E71 can lose about a second of its sound.

## Music

The volume keys change the loudness of music step by step on all ten phones, down to silence and back. The 5800, 6210
Navigator, N79 and N86 take 4 dB a step (the table in their own firmware) and the others 1.5 dB, so the lowest steps of the
first four are very quiet, and their ringing tone follows its own volume setting too. A paused song goes on from where it
stopped, also after a call.

## What does not work (engine limits)

- **The phone's own call audio**: the voice in a call is played by the PC app (see above), so the phone's volume keys,
  loudspeaker and mute do not change it, and the microphone is only recorded, not heard by anyone.
- **Sound in recorded video clips of the N95 8GB and N82**: they are recorded without sound whatever the Camera's setting
  says. The other phones that record clips record sound too.
- **Recorded speech on the E61 and N73**: their recorder works and saves a file, but the file is silent.
- **Some videos on the phone.** Every phone plays the clips it recorded itself (engine patch 0046), except the N73, which
  cannot record any here. Clips with a sound track, copied to the phone, play to the end on the 5800, 6210 Navigator
  and N79. Since engine patch 0047 a 320×240 H.264 clip runs at normal speed on the 5800, and the N95 8GB and N82 play
  clips with their sound (AAC, AMR and wideband AMR).
- Bluetooth **headsets** and the PC's own Bluetooth radio: the phone only knows the virtual "My PC" (search, pair,
  files both ways).
- WLAN: the phone never talks to a real access point – every network, also a copy of one around the PC, is
  virtual and leads to the PC's connection. WEP, WPA-Enterprise and ad-hoc networks are not there.
- The accelerometer always reports the phone held upright (on this firmware only the Camera uses it, to turn
  photos; the screen never turned by itself on an N95 8GB). USB is not emulated; use the files folder instead.
- Taking the SIM out of a running phone without it restarting. On the real phone the SIM sits under
  the battery, so that cannot happen there either; the N95 firmware ignored the removal notices that were tried (the 5800 was not tried).
  The SIM switch in Controls restarts the phone for you instead.
- Most web sites: the phone's 2008 browser cannot open today's HTTPS-only sites. Plain `http://`
  pages work.
- Operator "internet settings" messages are not accepted; make the access point by hand (below).
- Sound is passed to Windows through WSLg (measured: a ringing phone produces sound on WSLg's
  Windows output). If nothing is heard, check the Windows volume mixer. It can be switched off in Controls.

## Nokia 5800 XpressMusic

Its firmware is added to an installed engine with `bash engine/setup-5800.sh /mnt/c/path/to/unpacked/firmware`
(the unpacked RM-356 31.0.101 files; a few minutes). It then appears in the phone list.

| | |
|---|---|
| Phone software | boots through the first-start questions (region, date, time) to the home screen; menu and built-in apps open |
| Touch screen | the mouse on the screen is the finger: click to tap, hold and move to drag or scroll |
| Keys | Call, Menu and End on the picture; on the PC keyboard also Power (F4), Volume (F11/F12), Camera (Ctrl+C) and the lock switch (Ctrl+L) |
| Typing | letters and punctuation typed on the PC go into the open text box; Ctrl+V types the clipboard (see *Typing*) |
| Turning the phone | *Turned on its side* (right-click menu or Controls) turns the picture and tells the phone's accelerometer: the menu and the applications redraw in landscape and touch follows (engine patch 0017) (checked in the menu and the Music folder; the home screen was not checked). It turns only while the screen is lit and unlocked |
| Calls | *Call the phone* rings it with the caller's number; Answer, Mute, Hold and End call work; the other side's voice as on the N95 |
| SIM card | in or out, changed in one step with a restart as on the N95 (engine patch 0015: with the SIM in, the phone starts in its normal profile with the network shown, not in Offline) |
| Incoming text message | any sender and text, while the phone runs: "1 new message" appears and the message is in the Inbox (engine patches 0015 and 0016) |
| Screen light | after a minute or so without a touch the phone dims and then turns off its light; a tap or a key brings it back (engine patch 0018: the phone waits for its proximity sensor's driver before it turns the light on again; the emulator keeps showing the picture while the light is off) |
| Lock switch | L locks the touch screen and keys, L again unlocks |
| Power key | F4: a short press opens the phone's own list (*Switch off!*, *Lock screen and keys*, and the profiles General, Silent, Meeting, Outdoor, Pager, Offline). Choosing a profile changes it; *Switch off!* shuts the phone down and the app says the phone was switched off |
| Proximity sensor | *Controls → Proximity sensor*: tick "Something covers the sensor" during a call and the phone turns its light off and stops taking touches, as at your ear; untick and it comes back (engine patch 0018). The emulator keeps showing the picture while the phone's light is off |
| Camera | the phone's own Camera app (PC key Ctrl+C, or *Camera* in the menu): live viewfinder, the toolbar and settings, photos (3.2 megapixels, 2048×1536) with the after-shot screen, *Video mode* with MP4 clips (640×352, with sound (voice recorder and clips hear the PC's microphone when it is switched on, see *Microphone*; engine patch 0047)), their preview, and playing them in the Gallery, and *Options → Use secondary camera* for the front camera. It sees the same pictures as the N95's: the newest one in `phone-files/5800-xm/camera` (front: `camera-front`), or a drawn landscape. Photos and clips are copied to `phone-files/5800-xm/from-phone` at the next start (engine patch 0023). The front camera takes 320×240 photos with its on-screen button (the side key does not shoot there). Zoom and the picture settings (colour tone, contrast, ...) are accepted but do not change the picture; a clip with the front camera was not tried |
| GPS | as on the N95: the phone's GPS receiver has a fix at the place set in *Controls → GPS position* (applies when the phone restarts). Checked in *Applications → Location → GPS data → Position*: latitude, longitude, accuracy and altitude (engine patch 0024) |
| Maps | the Maps application starts, draws its map view and asks for Nokia's terms to be accepted (answer "No" to going online: the map servers are long gone). Nothing behind the terms screen was checked on this phone |
| WLAN | as on the N95: *Settings → Connectivity → Wireless LAN* opens the WLAN wizard, which finds the two virtual networks, "Nokia Emulator" (open) and "Nokia Emulator WPA2" (key `nokiaemu`), and connects to either; *Start web browsing* then loads pages through the PC's internet connection (engine patch 0025). Checked: both networks connect, and the phone's start page address came back from the internet and was shown. One test page (example.com) made the phone's browser close itself; other pages were not tried |
| Bluetooth | *Settings → Connectivity → Bluetooth*: switches on (tap the switch once), *Options → New paired device* finds "My PC" and pairs with a passcode; a file dropped in `phone-files/5800-xm/bluetooth-send` arrives in Messaging – Inbox, and a photo sent from Gallery (*Send → Via Bluetooth*) arrives in `phone-files/5800-xm/bluetooth` (engine patch 0028; checked on the test engine, not through the app window) |
| FM radio | *Music → Radio*: choose the region *Other*, answer *Yes* to the automatic scan, and it finds and saves the stations of the list; the next/previous buttons step through them (engine patch 0029). Stations play the sound files you give them (engine patch 0047, see *Sound for the radio*) |
| Battery, clock, sound | the same controls as the N95 (not each checked on this phone yet) |
| Installing apps | Java and Symbian apps install both ways: sent over Bluetooth, from *Messaging – Inbox*, and put on the memory card at the next start, from *File mgr. – Installed files* (see *Installing apps*; engine patches 0031 and 0034) |
| Files, phone state, screenshots, TV-out | as on the N95; its files are exchanged through `phone-files/5800-xm` |

On the 5800 some things take
seconds, the dialler most of all.

## Nokia N73

The N73 is in the phone list with a skin cut from a photograph, and every key on the picture can be
clicked: the soft keys, Call and End, the navigation key, Menu, the pencil key, Multimedia, C and the
keypad. It starts and reaches its home screen. Most of the checks below were made on a test copy of the
engine, driven with the same engine commands the app's Controls send; the app window itself was opened
once by the app's self-check (first start, a soft key, Menu, End and the Controls panel).

Its firmware is added to an installed engine with `bash engine/setup-n73.sh /mnt/c/path/to/unpacked/firmware`
(a few minutes; run here with the files below). The folder must hold the two flash files of the N73
Music Edition, RM-133, version 4.0839.42.2.1: `N73_4.0839.42.2.1_western_C00_PRD_cc.fpsx` and
`N73_rofx_4.0839.42.2.1_PRD.V05` (the language pack with English). The script also applies the kernel fix
this older phone needs to start at all (engine patch 0019) and the one its app installer needs (0033).

| | |
|---|---|
| Phone software | Nokia logo and start-up animation, then the first-start questions (city, time, date; left soft key each), then the home screen, about a minute and a half after starting. The menu and the built-in applications open (Messaging, Music player, File manager, Tools were opened) |
| Keys | soft keys, Menu, navigation and Select, Call, End, the digits, * and #, C and Multimedia (opens the music player) all act on the phone. Power (F4) opens the phone's list (*Switch off!*, *Lock keypad* and the profiles). The pencil key (F1 or E) is sent; what it does in a text box was not checked. The volume keys were not checked |
| SIM card | with the SIM in, the phone starts in its normal profile (engine patch 0021). The app tells the phone a full signal, so the bars show, and the operator's name stands on the home screen (engine patch 0046) |
| Calls | an incoming call rings with the caller's number, Call answers it, End ends it; an unanswered one is listed as missed. Dialling a number and Call starts an outgoing call, which connects when the other side answers. The other side's voice was not checked on this phone |
| Text messages | an incoming text shows *1 new message* and opens with its sender and text (engine patch 0021); a text written on the phone is sent |
| Clock | *Set the phone's clock to the PC's* works: the home screen showed the PC's date |
| Sound | with sound on, the phone opens its sound output to the PC and played its ring tone into it. Nobody listened to it |
| Files | a file put in `phone-files/n73/to-phone` was in the phone's memory card (*File manager → Other*) after the next start and opened there |
| Installing apps | a Java app and a Symbian app put on the memory card (*Install apps*, at the next start) install from *File manager – Installed files*; the Java app starts (engine patch 0033; see *Installing apps*) |
| Phone state | settings and the received message were still there after restarting. *Save* and *Restore phone state* were not tried on this phone |
| Battery | the bars follow the slider (1 bar at 15 %, full at 100 %) and run while the charger is in. The phone ignored the modem's battery message until it carried a count of its parts, which newer phones do not read (engine patch 0035) |
| Camera | works since engine patch 0043. The N73 has a sliding lens cover: right-click – Slide – *Lens cover open* starts the Camera with the main camera (viewfinder on its side, photos 2048×1536); closing the cover ends it. With the cover closed, *Camera* from the menu uses the front camera (since 22 December 2026 the picture shown after the photo is whole; before, only its top left part was). **Video clips are not possible**: this firmware leaves the encoding to a chip the engine does not have ("Hardware failure") |
| Bluetooth | *Tools – Bluetooth*: switches on, finds and pairs with *My PC* (any passcode), files both ways |
| FM radio | *Applications – Radio* (region *Other*): the search finds the stations of the stations file and saves them. Stations play the sound files you give them (engine patch 0047, see *Sound for the radio*). Infrared was not tried |
| Typing | letters and punctuation typed on the PC go into the open text box, as on the N95 (engine patch 0022; see *Typing*). Checked in a new contact's name: small letters, capitals, space, `. , - ; = / ' ? @` and a held digit. Pasting and Enter were not checked on this phone. The pencil key is F1 or Ctrl+E, Multimedia Ctrl+M |
| GPS, WLAN | the N73 has neither |

## Nokia N82

The N82 (RM-313, software 31.0.016, Symbian 9.2, S60 3rd Edition FP1) is in the phone list with a skin cut
from a product picture. Every key on the picture can be clicked: the selection keys, Call and End at the
sides, the navigation key, Menu, Multimedia, C and the number keys; the camera, Gallery, volume and power
keys are on the PC keyboard (C, G, + and -, F4). Its software is the N95 8GB's generation on an upright
screen, so the engine's N95 parts serve it (engine patch 0032: the model, and the camera's picture when
the phone turns its screen). All checks below were made on 21 Dec 2026 on a test copy of the engine, driven
with the same engine commands the app sends; **the app window itself was not opened with this phone yet**.

Its firmware is added to an installed engine with `bash engine/setup-n82.sh /mnt/c/path/to/unpacked/firmware`
(a few minutes). The folder must hold `RM-313_31.0.016_PR.C0R` and `RM-313_31.0.016_PR.v05`.

| | |
|---|---|
| Phone software | the first-start questions (region, date, time; Select each), then the home screen, about a minute and a half after starting. The menu, Messaging, Music, Tools and Applications open |
| Keys locking | this phone locks its keys by itself after a while (its own setting: Tools – Settings – General – Security – Phone and SIM card – *Keypad autolock period*). Unlock with the left selection key and then `*` |
| SIM card | with the SIM in, the phone starts in its normal profile with *3G* and the signal bars. The network name is not shown on the home screen |
| Calls | an incoming call rings with the caller's number, Call answers it and End ends it; a dialled call connects |
| Text messages | an incoming text arrives in Messaging – Inbox with its sender and text; a text written on the phone is sent |
| Camera | the camera key opens it (hold C). The viewfinder shows the picture from `phone-files/n82/camera` and a photo is taken (2592×1944). The Camera turns the screen on its side, as on the real phone: right-click – *Turned on its side* turns the phone picture with it. Video clips are recorded, without sound (engine patch 0043; before it a clip never ended), and play on the phone (0046). The front camera was not tried |
| GPS | GPS data – Position shows the position set in Controls |
| WLAN | WLAN wizard lists the networks of the PC side; the browser loaded a page over the open one |
| Bluetooth | switches on, finds and pairs with *My PC*; a file sent from the PC is offered and lands in the Inbox. Sending from the phone was not tried |
| FM radio | *Music – Radio* (region *Other*): the search finds the stations of the stations file. Stations play the sound files you give them (engine patch 0047, see *Sound for the radio*) |
| Installing apps | a Java app sent over Bluetooth opened the installer from the Inbox, asked its questions and finished with "Installation complete"; it is in Applications. A Symbian app put on the memory card at the next start installed from *File mgr. – memory card – Installs* and is listed in App. manager (phone date set back for its old certificate). A Java app installs that way too |
| Typing | letters typed on the PC go into the open text box |
| 3D graphics | the 3D chip is stood in for as on the N95 8GB: the Multimedia menu turns at about 17 pictures a second |
| Maps | starts (engine patch 0043: it needed the 3D library) and stops at Nokia's service terms, which are yours to accept |
| Battery | the bars follow the level set in Controls |
| Sound, files from the PC | not checked on this phone |

## Nokia E71

The E71 is in the phone list with a skin cut from a product picture, with the lettering of its keys drawn
again from a font. Every key on the picture can be clicked except the one marked `? !` (see *Keyboard*
below): the selection keys, Call and End, the navigation key, Home, Calendar, Contacts, E-mail and the
letter keyboard with Fn, Shift, Chr, space, Enter and backspace. Most of the checks below were made on a
test copy of the engine, driven with the same engine commands the app sends; the app window itself was
opened once by the app's self-check (first start, Select, Home, End, Calendar and the Controls panel).

Its firmware is added to an installed engine with `bash engine/setup-e71.sh /mnt/c/path/to/unpacked/firmware`
(a few minutes). The folder must hold the flash files of the E71, RM-346, version 200.21.118:
`rm346_200.21.118_prd.c00`, `rm346_200.21.118_prd.v14` and the two `.??U` files. The engine's E71 model
came as a bare outline; what made it start and take keys is engine patch 0026 (a settings file with the
wrong line ends stopped the phone during start, the key map, and the SIM and text message settings).
Camera, GPS, WLAN and Bluetooth come with engine patch 0027; the checks for them were made on the
test engine on 21 Dec 2026.

| | |
|---|---|
| Phone software | the first-start questions (region, date, time; Select each), then the home screen with its shortcuts, about three and a half minutes after starting. The menu, Messaging, Calendar and Contacts open |
| Keyboard | every letter key writes its letter; Shift and then a letter writes a capital; Fn and then a key writes the key's second character (the digits on R T Y, F G H, V B N and M; `* + - #`; `:` and `;`). The selection key and then Fn locks and unlocks the keys, as on the phone. **This firmware does not follow the picture's lettering everywhere:** `!` is Fn Q, `"` Fn W, `+` Fn E, `?` Fn I, `%` Fn A, `(` Fn S, `)` Fn D, `=` Fn L, and no key was found that writes `/` or does what the key marked `? !` should, so that key is not clickable. Chr is sent; it did nothing in a text message |
| One-touch keys | Home opens the menu, Calendar the calendar, Contacts the contacts, E-mail asks to define a mailbox |
| SIM card | with the SIM in, the phone starts in its normal profile with *3G* shown; the network is shown as `001 01`, not by the name given in Controls |
| Calls | an incoming call rings with the caller's number and Call answers it. Dialling a number and Call starts an outgoing call, which connects; End ends it. The other side's voice was not checked on this phone |
| Text messages | an incoming text arrives: the envelope and *1 new message* appear on the home screen (engine patch 0026) and it opens with its sender and text; a text written on the phone is sent |
| Typing | letters, capitals, digits and `. , ' @ ; - # ! " + * ? % ( ) = :` typed on the PC go into the open text box (see *Typing*); checked in a text message, also through the app window |
| Battery | the bars beside the battery sign follow the slider (1 bar at 15 %, 4 at 55 %, 7 at 100 %; checked with the engine of patch 0035) and run while *Charger connected* is on |
| Clock, sound, files, phone state | not checked on this phone |
| Camera | the Camera app shows the viewfinder with the test picture and takes a photo, which is saved on the memory card (*Images*). Video clips are recorded and play on the phone (engine patch 0043), with sound (voice recorder and clips hear the PC's microphone when it is switched on, see *Microphone*; engine patch 0047). The front camera was not tried on this phone (engine patch 0027) |
| GPS | *GPS data – Position* shows the latitude and longitude set in Controls, with accuracy and altitude. Maps starts and stops at Nokia's service terms, which are yours to accept |
| WLAN | the phone finds the two test networks; the open one connects and the browser loaded a web page over it. The network with a key (WPA2) connects too, and a page loaded over it |
| Bluetooth | switches on (the phone asks for its name the first time), finds *My PC* and pairs with it with a passcode; a file dropped for the phone arrives in Messaging – Inbox, and a picture sent from Gallery arrives on the PC side. The Bluetooth driver needed two changes for this phone (patch 0027) |
| Installing apps | a Java app sent over Bluetooth opened the installer from the Inbox, installed to the phone memory, is listed in *Installations* and starts. A Symbian app put on the memory card at the next start installed from *Office – File mgr. – memory card – Installs*, after *Software installation* was set to *All* (see *Installing apps*) |
| FM radio | *Media → Radio* opens, asks for the region once (choose *Other*), and the search buttons find the stations of the list (87.50 → 88.50 → 91.30 MHz in the check). (engine patch 0029). Stations play the sound files you give them (engine patch 0047, see *Sound for the radio*) |

## Nokia 6124 classic

The 6124 classic is the Vodafone version of the 6121 classic: the same phone with another name on it.
The emulator's 6124 classic runs the **6121 classic's software** (RM-308, version 05.11, Symbian 9.2,
S60 3rd Edition FP1, 240×320), because that is the firmware at hand; the 6124's own files (RM-422) would
differ in the operator's start-up picture and menu items. The phone in the list is cut from a product
picture of the 6124 classic. **The picture is not part of this repository.**

Add it to an installed engine with your own firmware files (unpacked, never an installer that is run):

```powershell
wsl -d Ubuntu -u root -- bash "/mnt/c/path/to/Nokia Emulator/engine/setup-6124.sh" "/mnt/c/path/to/RM-308 05.11"
```

| | |
|---|---|
| Start | boots to the first-start questions (region, date, time) and then the home screen, in about a minute and a half |
| Keys | soft keys, Menu, Clear, Call, End, the scroll key and the keypad, on the picture and on the PC keyboard (the N82's PC keys) |
| SIM card | with the SIM in, *3G* and the signal bars are shown |
| Calls | an incoming call rings with the caller's number, Call answers, End hangs up; its number among the open phones is 0722006124 |
| Text messages | an incoming text arrives in the Inbox with the sender's number; a text written on the phone is sent (*New SMS* on the home screen) |
| Camera | the Camera (right soft key on the home screen) shows the viewfinder and takes a photo; with the PC's webcam switched on in Controls it shows the live picture (tried with a moving test pattern, not a real webcam). The Camera turns the picture on its side, as on the real phone: choose *Turned on its side* for the window. Video clips are recorded and play on the phone (engine patch 0043), with sound (voice recorder and clips hear the PC's microphone when it is switched on, see *Microphone*; engine patch 0047) |
| Bluetooth | switches on; a file put in `bluetooth-send` is offered ("Receive message via Bluetooth from My PC?") and lands in the Inbox |
| FM radio | *Media – Radio* opens, the tuner seeks and finds the stations of the stations file (88.5 MHz found). Stations play the sound files you give them (engine patch 0047, see *Sound for the radio*) |
| Install apps | a Java app sent over Bluetooth installs from the Inbox and appears in *Applications – My own*. A Symbian `.sis` and the next-start route were not tried |
| Battery | the level set in Controls shows in the battery bars |
| Not there | no GPS and no WLAN (the real phone has neither). Sound was not checked |

Checked on a test engine on 21 December 2026 (engine patch 0037). The phone window itself was not operated.

## Nokia 6210 Navigator

The 6210 Navigator (2008) is a slide phone built around GPS. The emulator runs its own software (RM-367,
version 05.501, Symbian 9.3, S60 3rd Edition FP2, 240×320). The phone in the list is cut from a product
picture of the phone slid open. **The picture is not part of this repository.**

Add it to an installed engine with your own firmware files (unpacked, never an installer that is run):

```powershell
wsl -d Ubuntu -u root -- bash "/mnt/c/path/to/Nokia Emulator/engine/setup-6210.sh" "/mnt/c/path/to/RM-367 05.501"
```

| | |
|---|---|
| Start | boots to the first-start questions (region, time, date) and then the home screen, in under two minutes |
| Keys | soft keys, Menu, Clear, Call, End, the scroll key and the keypad, on the picture and on the PC keyboard (the N95's PC keys). Power is F4. The blue Navigator key (Ctrl+M) opens Maps, the camera key is Ctrl+C. Left alone, the phone locks its keys: *Unlock keys* in the phone menu (or Left softkey, then Right softkey at once) unlocks them |
| SIM card | with the SIM in, *3G* and the signal bars are shown |
| Calls | an incoming call rings with the caller's number, Call answers, End hangs up; a dialled call connects. Its number among the open phones is 0722006210 |
| Text messages | an incoming text arrives (envelope on the home screen). Sending one was not tried |
| GPS | *Applications – GPS data – Position* shows the position set in Controls (latitude, longitude, altitude, accuracy). Maps starts and stops at Nokia's service terms, which are yours to accept. The compass chip has a stand-in (engine patch 0043) that Maps switches on; no heading was seen on the screen yet |
| Bluetooth | switches on; a file put in `bluetooth-send` is offered ("Receive message via Bluetooth from My PC?") and lands in the Inbox, and a picture sent from the phone arrives on the PC. A sender refused with "block all future requests" is on the phone's own *Blocked devices* list |
| FM radio | *Applications – Radio* opens, the tuner seeks and finds the stations of the stations file. Stations play the sound files you give them (engine patch 0047, see *Sound for the radio*) |
| Battery | the level set in Controls shows in the battery bars |
| Camera | the Camera app (*Applications – Camera*): live viewfinder and photos (3.2 megapixels, 2048×1536). It turns the picture on its side, as on the real phone: right-click – *Turned on its side*. Needed engine patch 0041 (the app's second camera handle has to be confirmed before the first one is switched on). *Video mode* records clips (640×480, with sound (voice recorder and clips hear the PC's microphone when it is switched on, see *Microphone*; engine patch 0047)), and they play from the Gallery |
| Install apps | a Java app queued in *Install apps* (next start) is on the memory card under *Office – File mgr. – Memory card – Installed files*; opening it installs it and it starts ("Hello Emulator"). The card is 1900 MB: with an empty 1 GB card the phone's installer crashed (its firmware cannot show 1000–1023 MB free). An older 1 GB card is moved into a larger one at the next start. A file sent over Bluetooth right after switching Bluetooth on was refused twice before 22 December 2026 (the PC now offers it again until the phone is ready); .sis files were not tried |
| Turning the phone | right-click – *Turned on its side* tells the phone's accelerometer, and the screen turns with it after a few seconds, arrow keys included (*Sensors* is on from the start, since 22 December 2026) |
| Not tried | sound |
| Not there | no WLAN (the real phone has none) |

Checked on a test engine on 21 December 2026 (engine patch 0040). The phone window itself was not operated.

## Nokia N79

The N79 (2008) runs its own software (RM-348, version 30.019, Symbian 9.3, S60 3rd Edition FP2, 240×320).
The phone in the list is cut from a product picture of a white N79. **The picture is not part of this
repository.**

Add it to an installed engine with your own firmware files (unpacked, never an installer that is run):

```powershell
wsl -d Ubuntu -u root -- bash "/mnt/c/path/to/Nokia Emulator/engine/setup-n79.sh" "/mnt/c/path/to/RM-348 30.019"
```

| | |
|---|---|
| Start | the first-start questions (region, time, date), then the home screen, one to two minutes after switching on |
| Keys | every key on the picture, and on the PC keyboard; Power F4, Volume F11/F12, Camera Ctrl+C, Multimedia Ctrl+M |
| Lens cover | right-click – *Lens cover open* starts the Camera, closing it ends it. The camera key opens the cover first |
| Calls and text messages | in and out, with the caller's number |
| SIM card, battery | in or out; *3G* and the bars; the battery bars follow Controls. The operator's name shows on the home screen (engine patch 0046) |
| Camera | viewfinder and photos (2592×1944) with the main camera, 320×240 with the front camera (take those with Select, not the camera key), the live webcam picture, and video clips (640×480, with sound (voice recorder and clips hear the PC's microphone when it is switched on, see *Microphone*; engine patch 0047)), which play in *Photos* |
| GPS | *Tools – Connectivity – GPS data* shows the position set in Controls. Maps starts and stops at Nokia's service terms, which are yours to accept |
| WLAN | *Tools – WLAN wiz.* finds both virtual networks, joins the open one and the WPA2 one, and the browser loads pages |
| Bluetooth | files both ways with *My PC* |
| FM radio | *Music – Radio*: tunes and seeks through the stations file. Stations play the sound files you give them (engine patch 0047, see *Sound for the radio*) |
| Installing apps | Java and Symbian apps, over Bluetooth and from the memory card |
| Typing | letters and punctuation typed on the PC go into the open text box |
| Turning the phone | right-click – *Turned on its side* tells the phone's accelerometer, and the whole screen turns with it after a few seconds, arrow keys included (*Sensors* is on from the start). As on the real phone it stays upright while the keypad is locked; in the first minute after the start it does not turn yet |
| Not there | the touch ring round the navigation key (no model of its sensor) |

## Nokia N86 8MP

The N86 8MP (2009) is a phone that slides both ways: down for the number keys, up for the music keys. The
emulator runs its own software (RM-484, version 20.115, Symbian 9.3, S60 3rd Edition FP2, 240×320). The
phone in the list is cut from a product picture of the phone slid open. **The picture is not part of this
repository.**

Add it to an installed engine with your own firmware files (unpacked, never an installer that is run):

```powershell
wsl -d Ubuntu -u root -- bash "/mnt/c/path/to/Nokia Emulator/engine/setup-n86.sh" "/mnt/c/path/to/RM-484 20.115"
```

| | |
|---|---|
| Start | the first-start questions, then the home screen, one to two minutes after switching on |
| Slide | right-click – Slide: closed, keypad open (the number keys can then be clicked), landscape with the music keys out, and *Turned on its side* for the Camera, which always draws its picture sideways. The phone hears each slide and asks *Lock keypad?* when one closes |
| Keys | every key on the picture, and on the PC keyboard; Power F4, Volume F11/F12, Camera Ctrl+C, and the music keys: play Ctrl+P, stop Ctrl+O, previous and next Page Up and Page Down |
| Lens cover | right-click – *Lens cover open* starts the Camera, closing it ends it. The camera key opens the cover first; press it again to take the photo |
| Calls and text messages | in and out, with the caller's number |
| SIM card, battery | in or out; *3G* and the bars; the battery bars follow Controls. The operator's name shows on the home screen (engine patch 0046) |
| Camera | viewfinder and 8 megapixel photos (3264×2448), the front camera (320×240, taken with Select), and video clips (640×480, with sound (voice recorder and clips hear the PC's microphone when it is switched on, see *Microphone*; engine patch 0047)), which play in the phone's player |
| Music player | plays, and the music keys work |
| GPS | *Applications – GPS data* shows the position set in Controls. Maps starts and stops at Nokia's service terms, which are yours to accept |
| WLAN | finds both virtual networks, joins them, and the browser loads pages |
| Bluetooth | files both ways with *My PC* |
| FM radio | *Music – FM radio*: tunes and seeks through the stations file. Stations play the sound files you give them (engine patch 0047, see *Sound for the radio*) |
| Installing apps | a Java app from the memory card (*Applications – Office – File mgr.*) installs and starts. .sis files were not tried |
| Typing | letters and punctuation typed on the PC go into the open text box |
| Not there | the Ovi Store application (its service is gone) |

## Nokia E61

The E61 (2006) is a wide phone with a full keyboard and no camera. The emulator runs its own software
(RM-89, version 3.0633.09.04, Symbian 9.1, S60 3rd Edition, 320×240). The phone in the list is cut from a
photograph of a silver E61. **The picture is not part of this repository**; a stock picture's marks, if
it has any, stay in it.

Add it to an installed engine with your own firmware files (unpacked, never an installer that is run):

```powershell
wsl -d Ubuntu -u root -- bash "/mnt/c/path/to/Nokia Emulator/engine/setup-e61.sh" "/mnt/c/path/to/RM-89 3.06"
```

| | |
|---|---|
| Start | boots to the first-start questions (city, time, date) and then the home screen, in about two minutes |
| Keys | soft keys, Menu, Call, End, the joystick and the whole keyboard, on the picture and on the PC keyboard |
| Typing | letters; digits with the blue arrow key (on the home screen the digit keys dial without it); `, ;` and `. :`; both Shift keys; Backspace, Enter, Space; *Chr* opens the symbol table. The codes of the `( &`, `) /` and `@ '` keys are not known: the first two write `[` and `]`, the third opens the symbol table (where `@`, `(`, `)` and `/` are). The e-mail key does nothing |
| SIM card | the SIM is accepted; the signal bars and, since engine patch 0046, the operator's name are shown |
| Calls | an incoming call rings and shows the caller's number, Call answers, End hangs up, a call the caller gives up shows as a missed call; a dialled call connects. The ringing profiles work since engine patch 0042: before it the phone stopped reacting at the first key during ringing (stopping the tone asked the sound chip a question whose answer the phone did not accept). Since 22 December 2026 a call that rings after a file came in by Bluetooth no longer stops the phone (a sound cut off at the wrong moment was reported as finished twice), and the tones do not run out after a handful |
| Text messages | an incoming text arrives ("1 new message") and opens with the sender's number. Sending one was not tried |
| Battery | the level set in Controls shows in the battery bars |
| Install apps | a Java app queued in *Install apps* (next start) is on the memory card under *Office – File mgr.* – memory card – *Installed files*; opening it installs it ("Installation complete") and it starts (give it 10 to 20 seconds the first time). .sis files were not tried |
| Bluetooth | since engine patch 0043: switches on, files both ways with *My PC* |
| WLAN | since engine patch 0043: finds the two virtual networks, joins the open one and the WPA2 one (key `nokiaemu`), and the browser loads pages over them. From the phone the PC itself is 10.0.3.2 |
| Not tried | sound |
| Not there | no camera, GPS or FM radio (the real phone has none) |

Checked on a test engine on 21 December 2026 (engine patch 0039). The phone window itself was not operated.

## Phones talking to each other

Several phones can be on at the same time: right-click a phone – **Open another phone...** – and switch
on a second one from the list. Every phone has its own telephone number (Controls – SIM card – *This
phone's number*; to begin with 0722 and the model: N95 8GB 0722000095, 5800 0722005800, E71 0722000071,
N73 0722000073, N79 0722000079, N82 0722000082, N86 8MP 0722000086, E61 0722000061, 6124 0722006124,
6210 Navigator 0722006210). The app is the exchange between them:

- **Calls.** Dial another open phone's number: that phone rings and shows the caller's number. When it
  answers, the caller's call connects; when either side hangs up or rejects, the call ends on both. A
  phone that is already in a call gives "busy". There is no voice between the phones (the spoken
  sentence of Controls is left out in such a call). Numbers that belong to no open phone behave as
  before: the other side answers by itself.
- **A phone that is still starting.** A call to it waits ("The phone rings as soon as it has finished
  starting") and then rings; a text waits too. Before engine patch 0046 such a call was lost, and on the N86
  later calls stayed silent. A text that comes while a phone rings is delivered after the call is answered or over,
  so the Call key answers the call and does not open the message.
- **Text messages.** A text sent to another open phone's number arrives in that phone's Inbox from the
  sender's number, with the text as written (long texts in parts and special characters included). The
  sending phone shows it in *Sent*. A text to any other number is sent into nothing.
  The SIM card brings a *message centre number* since engine patch 0047, so the phone does not ask for one. A
  phone used before gets it at its next start, with nothing else on it changed; a number you typed yourself stays in use.

Checked between the N95 8GB and the 5800, in both directions, on test engines driven by the same
exchange code as the app (calls: ring, answer, hang up from either side; texts: "Ho" and a reply). The
phone windows themselves were not operated for this check, and the E71 and N73 were not tried yet.
Needs engine patch 0030 (run `engine\setup.sh` again: it rebuilds QEMU).

### Several of the same phone

Under every phone in the list there is a second button, **Another one**. It switches on a further copy
of that phone beside the first: a second N73, a third N95, up to nine of each. A copy is a separate
phone in every way:

- its own memory and memory card (it starts like a new phone, with the first-start questions), kept
  between runs like the first one's;
- its own files folder `phone-files\<phone>-2` (`-3`, ...) and its own settings and Install apps list;
- its own number, which you can change in Controls – SIM card – *This phone's number* like any other:
  to begin with the first digit after 0722 counts the copy (second N95 8GB 0722100095, third 0722200095);
- its window title says which one it is ("Nokia N73 (2)").

Copies call and text each other, and the other phones, exactly as above. From the command line:
`run.bat n73-photo --copy 2`.

Checked on test engines: two N73s on at once, each with its own memory (the first at its home screen,
the second at its first-start questions); the first dialled 0722100073 and the second rang showing
0722000073. Each running phone needs about as much PC memory as the first.

## Play together: lobbies

Phones on **different PCs** can call and text each other, with live voice. One person makes a
**lobby** with a name and a password; the others see it in their list and join. The open phones of the people
in one lobby are one telephone network. Open it with **Play together...** in the phone list, or from a phone's menu.

| | |
|---|---|
| Create | type a lobby name and a password, press *Create lobby*. Your emulator hosts it (port 6120, or the next free one) and you are in it at once |
| Join, same network | lobbies on your home network **show up by themselves** in *Join a lobby* (the list asks the network every couple of seconds; nothing leaves the local network and no password is in it). Click one, type its password, *Join* |
| Join, from elsewhere | the host sends you the **invite code** shown under *Create lobby* (like `7K2M-Q0FA-9XTB`: the address and port in twelve characters, with a check against typing mistakes). Type it in *invite code / address*, with the password. An address (`203.0.113.7` or `name:port`) works there too |
| From far away | the others need to reach the host's port. Tick *Friends outside my home network can join (asks my router)* before creating: the emulator asks the router to pass the port on to this PC, shows your public address, and takes the opening back when you stop. If the router does not answer (UPnP off), forward the port (TCP) to your PC by hand, or put the PCs in one VPN When the router agrees, the invite code carries your public address and works from anywhere on the internet. There is no central server of this project that lobbies register with: without the router opening, a forwarded port or a shared VPN, a lobby cannot be reached from outside your network |
| Lobbies | several lobbies on one server; phones only reach phones of their own lobby. Each can have a key. An empty lobby disappears |
| Calls | dial a number shown in the lobby list: that phone rings with your number, answering connects both, either side hanging up ends it. A busy or switched-off phone gives the busy tone |
| Voice | while a call is answered your microphone goes to the other side and you hear theirs, live (16 kHz, about 16 kB a second each way). Mute either direction from the phone's right-click menu (*Call: sound*) or with **Ctrl+M** for the microphone. There is no echo removal – use headphones |
| Texts | a text sent to a number in the lobby arrives on that phone |
| Chat | a line of text to everyone in the lobby, in the window |
| On one PC | while a lobby is joined its server also connects the calls between your own open phones |

Things to know: the microphone is on in a lobby call unless you untick *Use my microphone in lobby calls*;
when the call ends the microphone stops. There is no video calling: the firmware's own *Video call* (a 3G H.324M
call through the modem and the video chip) is not emulated, so choosing it on the phone does not connect, and the
emulator does not add a picture of its own. The
connection is **encrypted** (a fresh key for every connection, AES-GCM), and the server password is proved, never
sent. With a password nobody in between can read or pose as the server; without one a listener is still shut
out, but the two ends cannot tell whether somebody sits in between – so set a password. Both sides need the
same version of the emulator.

Checked on 21 December 2026 with two test phones (N95 8GB and 6124 classic), each joined to a lobby through
its own connection: call, ring with the caller's number, answer, sound both ways (a made-up tone), hang-up, and a text ("Hi") arriving. The router request was checked against a made-up router on
the PC only. Not checked: two real PCs over the internet, a real router, a real microphone and webcam, and the
windows operated by hand.

## Installing apps

*Install apps...* in the phone's right-click menu (also a button in Controls) takes app files from the
PC to the phone: Java apps (`.jar`, `.jad`) and Symbian apps (`.sis`, `.sisx`). Choose them or drop them
on the window. For each file it shows the name and version found inside it and a hint whether it suits
the phone: a Symbian file lists the S60 editions it was made for, and the phone decides in the end.
The window only carries files; the installing is done by the phone's own installer.

| | |
|---|---|
| At the next start (every phone) | the file waits in `to-phone/Installs` of the phone's files folder and is copied to the folder *Installs* of the phone's memory (E:) when the phone starts. The N95 8GB shows it as *Installs* (File mgr., mass memory tab), the 5800 and the N73 as *Installed files* on the memory card. Opening the file there starts the installer |
| Now, over Bluetooth (N95 8GB, N82, E71, 5800) | while the phone runs, the file goes to `bluetooth-send`; with Bluetooth on, the phone asks "Receive message via Bluetooth from My PC?" and puts it in Messaging – Inbox, where opening it starts the installer |
| Waiting and sent | the window lists what waits and what went, and a waiting file can be removed, offered again or moved to the other way |

What was checked with the firmware (20 Dec 2026), with two test apps: a one-screen Java app made for the
test, and `sqlite3_selfsigned.sis` from Nokia's SDK, a self-signed Symbian package from 2010.

- **N95 8GB, Java app at the next start:** the file was in *Installs*; the phone asked "Install Hello
  Emulator?", warned that it is untrusted, asked where to install, installed it; it was then in
  *Applications* and started.
- **N95 8GB, both apps over Bluetooth:** both arrived in the Inbox. The Symbian one was first refused by
  the phone with "Expired certificate" (its signature is from 2010). With the phone's date set back to
  2010 (Clock – Options – Settings) it installed, and App. manager lists it as installed. The Java app
  was not installed a second time from the Inbox.
- **E71, Java app over Bluetooth (21 Dec 2026):** it arrived in the Inbox; opening it started the
  installer ("Install Hello Emulator?", the untrusted warning, the details, where to install), it
  installed, and it is in *Installations* and starts.
- **E71, Symbian app at the next start (21 Dec 2026):** the file was in *Office – File mgr. – memory card
  – Installs*. At first the phone answered "Certificate error. Contact the application supplier." – a new
  E71 only accepts signed apps, as the real phone does. After *Installations – App. mgr. – Options –
  Settings – Software installation – All* (and the date set back to 2011 for this app's old certificate)
  it asked its questions and installed; the phone's installation log lists it as installed. The Java app
  beside it opens the installer from there as well.
- **N82, Symbian app at the next start (21 Dec 2026):** from *Tools – File mgr. – memory card – Installs*
  the phone asked "Install sqlite3?", gave the untrusted warning, the details, where to install and what
  the app may do, and App. manager then lists it as installed (date set back to 2011 as well). The Java
  app beside it installs from there as well.
- **5800 XpressMusic, over Bluetooth (21 Dec 2026):** the Java app opened the installer from the Inbox,
  asked its questions (the untrusted warning, *Install to: C: Phone mem. / E: Memory card*), showed
  "Installation complete", and *Start* ran it. The Symbian app answered "Expired certificate" until the
  phone's date was set back to 2011; then it asked the same questions plus the list of what the app may
  do, and the phone's install log recorded success.
- **5800 XpressMusic, at the next start (21 Dec 2026):** from *File mgr. – E: Memory card – Installed
  files* the Java app opened the installer, asked its questions and showed "Installation complete"; the
  Symbian app asked its questions, showed "Installing" and returned to the list (its closing note was not caught).
  Before, File manager answered "Unable to open. File type not supported." for every app file and showed
  a "?" beside Java files. The cause was in the engine's kernel: File manager asks for the first 256
  bytes of a file to learn its type; the 5800's file server first hands back an empty buffer and then lets
  the memory card's driver fill it in directly, and the kernel, when the request finished, wrote the
  "empty" length back over the driver's. The bytes arrived but with length 0, so no file had a type.
  The kernel now keeps the two in step (engine patch 0034; `engine/setup-5800.sh` applies it and builds
  the kernel again). The kernel is shared: the N95 8GB image was built again with it, starts and rings on an
  incoming call, and so do the N73, E71 and N82 images built with it afterwards.
- **`.jad` with its `.jar`, and `.sisx` (21 Dec 2026, N95 8GB):** a `.jad` description file beside its
  `.jar` in *Installs* opened the installer ("Install Hello Emulator?") and went through to the end of the
  "Installing" bar. A `.sisx` file opened the installer the same way a `.sis` does ("Install sqlite3?");
  it was not carried further, the file being the same app as the `.sis` already checked.
  The installer used to stop after the security question. The cause is a mistake in the 5800's own
  firmware: its "install to which memory" list crashes while a drive has between 1000 and 1023 MB free,
  and the emulator's empty memory card was exactly 1 GB. The card is now 1900 MB (engine patch 0031); a
  card of the old size is enlarged at the next start with everything on it kept. Filling the card until
  1000 to 1023 MB are free brings the crash back, as it would on a real 5800.
- **N73, at the next start (21 Dec 2026):** both files were in *File manager – memory card – Installed
  files*. The Java app asked its questions, installed, is listed in *App. manager* as installed, shows in
  *Applications* and starts. The Symbian app, with the phone's date set back as above, asked its
  questions ("Application not compatible with phone. Continue anyway?", where to install, its access
  list) and finished with "Installation complete". (The N73 had no Bluetooth in the emulator then.)
  Before, the installer stayed at "Installing" for ever. The cause was timing: the phone's Java manager
  starts a helper thread and only afterwards begins to wait for its "ready" signal, which works on a real
  phone because the starting thread keeps running. In the emulator the helper sometimes ran first and
  the signal was lost. The engine's kernel now lets a thread that starts another one keep running
  (engine patch 0033; `engine/setup-n73.sh` applies it and builds the kernel again).
- Not tried: a `.jad` with its `.jar`, a `.sisx`, a Symbian app signed by Symbian Signed, an app for
  the older Symbian versions (the window marks those as unlikely to install), dragging files onto the
  window with the mouse (adding goes through the same code as *Choose files*), large apps.

If the phone refuses an unsigned app, set App. manager – Options – Settings – Software installation to
*All*. A phone whose engine can install apps is marked with the feature `install` in its `phone.json`;
without it the window says what is known for that phone.

## Internet on the phone

The phone uses "mobile data" that the engine passes to the PC's network. It needs the SIM in and,
once, an access point on the phone:

1. Menu → Tools → Settings → Connection → Access points. Answer **Yes** to "Define now?"
   (or Options → New access point).
2. Leave *Data bearer* on **Packet data**, open *Access point name*, type `internet`, press OK,
   then Back.
3. Open Web, type an address, and choose that access point when asked.

The access point is kept with the phone's state.

## Requirements

- Windows 11 with WSL2 and an Ubuntu distribution (`wsl --install -d Ubuntu`), about 15 GB free for one phone and 30 GB for all ten.
  Keep a few GB free afterwards as well on the drive with WSL's disk (C: unless you moved it): that disk is a file that
  grows, and when the drive is full WSL stops writing and every phone stops with it. The app says so and does not start a
  phone with under 300 MB free. To put it on another drive, close the phones, then `wsl --shutdown` and
  `wsl --manage Ubuntu --move D:\WSL\Ubuntu`; the phones and their saved state go with it.
- Java 21 or newer (JDK) on the PATH.
- For the live webcam picture only: ffmpeg on the PATH (`winget install Gyan.FFmpeg`).
- The phone's firmware files, of the version in the table of *Import firmware*.
- Only for rebuilding the pictures: Node.js, and for the photo skin the upscaler that `engine/setup-upscaler.sh` installs in WSL (PyTorch and the Real-ESRGAN model, about 1 GB).

## Import firmware

1. Start the program (`run.bat`) and press **Open roms folder**. The folder `roms` lies beside `run.bat`; the program makes it.
2. Drop your firmware in: loose files, whole folders, or `.zip`, `.rar` and `.7z` archives, for one phone or for all of them, in any
   order. The program looks into the folder every few seconds and sees by itself which phone each file is for.
3. At a phone whose files are complete the button **Import firmware** turns blue. Press it. **Show progress** shows what is being
   done; several phones wait for each other. When it is finished the button says **Switch on**.

The first import also builds the engine, once for all phones: it downloads about 4 GB of free
software and then works for about half an hour on a fast PC, an hour or more on a slower one. It needs about 16 GB of disk.
Every further phone takes a few minutes. You can stop an import or close the program; the next import goes on after the last finished step. Your own files in `roms` are only read. After an import they are
not needed any more, but keep them: a later version of the engine may want to build the phone again.

A phone takes exactly this version. Another one is named in the list but not used; other language variants of the same
version are not recognised either.

| Phone | Type | Version | Files |
|---|---|---|---|
| Nokia N95 8GB | RM-320 | 35.0.001 | `RM-320_35.0.001_PR.C0R`<br>`RM-320_35.0.001_PR.v05`<br>`RM320_31.0.002_025_xxx_U01_uda.fpsx` (if you have it) |
| Nokia 5800 XpressMusic | RM-356 | 31.0.101 | `RM-356_31.0.101_prd.core.C00`<br>`RM-356_31.0.101_prd.rofs2.V05`<br>`RM-356_31.0.101_C01_prd.rofs3.fpsx`<br>`RM356_31.0.008_020_xxx_U01.uda.fpsx` (if you have it) |
| Nokia N82 | RM-313 | 31.0.016 | `RM-313_31.0.016_PR.C0R`<br>`RM-313_31.0.016_PR.v05` |
| Nokia 6124 classic | RM-308 | 05.11 | `rm308_05.11_prd_core.fpsx`<br>`rm308_05.11_prd_v04_01_baltian.fpsx` |
| Nokia 6210 Navigator | RM-367 | 05.501 | `rm367_05.501_prd_core.fpsx`<br>`rm367_05.501_prd_v02_01_euro2.fpsx`<br>`rm367_05.501_prd_vc00_01_Navigator.fpsx`<br>`rm367_05.501_prd_uda.fpsx` (if you have it) |
| Nokia N79 | RM-348 | 30.019 | `RM-348_30.019_prd.core.fpsx`<br>`RM-348_30.019_005_prd.language.fpsx`<br>`RM-348_30.019_53.1_prd.customer.fpsx`<br>`RM-348_30.019_001_U001.uda.fpsx` (if you have it) |
| Nokia N86 8MP | RM-484 | 20.115 | `RM-484_20.115_prd.core.fpsx`<br>`RM-484_20.115_005_prd.language.fpsx`<br>`RM-484_20.115_55.1_prd.customer.fpsx`<br>`RM-484_20.115_003_U001.uda.fpsx` (if you have it) |
| Nokia E71 | RM-346 | 200.21.118 | `rm346_200.21.118_prd.c00`<br>`rm346_200.21.118_prd.v14`<br>`rm346_200.21.118.01U` (if you have it) |
| Nokia N73 | RM-133 | 4.0839.42.2.1 | `N73_4.0839.42.2.1_western_C00_PRD_cc.fpsx`<br>`N73_rofx_4.0839.42.2.1_PRD.V05` |
| Nokia E61 | RM-89 | 3.0633.09.04 | `rm89_m128_h20_ks_prod_306330904_c00_combined.bin`<br>`rm89_m128_h20_ks_prod_306330904_v05_variant.bin` |

Installers (`.exe`) are not opened: unpack them yourself. If an import fails, the phone says why, and
`out/import/<type>.log` has every line.

By hand, from a WSL shell as root, the same is done by `engine/setup.sh` (the engine) and then the phone's own
`engine/setup-….sh` with the folder of its unpacked files.

## Run

```
run.bat
```

opens the phone list. Choose a phone and press **Switch on** (a new phone needs its firmware first, see above). The first start takes a few minutes and asks for your region, the
date and the time. You can just confirm them: from the second start on, the phone shows the PC's date and time
(unless you chose a city yourself).
`run.bat n95-8gb-photo` (a folder name under `phones/`) starts that phone at once.

- **Left mouse button** on a key presses it; on the phone's body it drags the phone; on a touch
  screen it is the finger.
- **Right mouse button** opens the menu: Controls, Slide, Size, screenshots, the keyboard key list,
  Unlock keys, Restart, Save phone state, Go back to saved state, Reset to factory, Open another phone,
  Close this phone.
- The **strip beside the phone** has close, minimise, Controls, next slide position, screenshot, menu.
- **Controls** holds the battery, charger, SIM card, calls, incoming text message, sound, clock and slide.
- **Locked keys** (a key symbol on the screen, "Unlock" above the left soft key): press the left soft
  key and at once the right soft key (N95 8GB, N86, 6210) or `*` (N73, N79, N82, 6124) – or pick *Unlock keys*
  in the menu, which knows each phone's keys. A factory-new phone locks its keys
  after an idle minute; Menu > Tools > Settings > General > Security > Phone and SIM card >
  Keypad autolock period > None switches that off. On the E71 the same two keys lock a phone
  that is not locked, as on the real one: use it only while the key sign is on the screen.

### PC keyboard

| Phone key | PC key |
|---|---|
| Left / right soft key | F5 or `[` / F7 or `]` |
| Navigation, select | arrow keys, Enter |
| Menu | F8 or Home |
| Call / End | F2 / F3 or End |
| Clear | Backspace or Delete |
| 0–9, `*`, `#` | digits (also numpad), F9, F10 |
| Multimedia, Gallery, Camera | Ctrl+M, Ctrl+G, Ctrl+C |
| Volume up / down | F11 / F12 |
| Power | F4 |

The full list is in the menu under *Keyboard keys...*.

### Typing

On the N95 8GB, the 5800, the N73 and the E71 the PC keyboard also types: when a text box is open on the phone, letters,
space and punctuation go into it as on a keyboard attached to the phone, and **Ctrl+V** types the
clipboard's text (up to 500 characters). That is why the phone keys that had a letter are pressed with
Ctrl (Ctrl+C for the camera, Ctrl+L for the 5800's lock switch).

- What can be typed: a–z, A–Z, space, Enter in a paste, and `. , / - ; ' = ? : @ < > _ +`. Other
  characters (accented letters, `!`, brackets) have no key and are left out; use the phone's own
  symbol table for those.
- A digit key is the phone's keypad key, so in a text box a short press cycles letters as on the
  phone; hold it down for the digit. A paste holds digits for you.
- Capitals and the symbols `? : @ < > _ +` take about a second each: the firmware treats a short Shift
  as its edit key and opens a menu, so the app uses Caps Lock or a long Shift behind the scenes.
- On the 5800 Backspace, Enter and the arrow keys reach the text box as well.

Checked with keys sent to a test phone (a contact's name on the N95, a search box on the 5800), not yet
by typing in the app window. The engine side is patch 0020.

## Phones and skins

Each folder under `phones/` is one skin of a phone: a `phone.json` (name, engine device, screen
position, slide states, key areas and PC keys) and the pictures it names.

A phone is shown as a photograph of the real phone when you have one. Without one, the window shows only
the phone's screen, and its keys are on the PC keyboard (right-click for the list).
The photographs are not part of this repository. To build the pictures from your own:

- `phones/5800-xm-photo` — the 5800 cut from a photo of the phone. **The photo is not part of this
  repository.** Put your own photo (the phone upright on white, 469×1000) at
  `phones/5800-xm-photo/source/photo.png` and run `phones\5800-xm-photo\make-skin.bat`.
- `phones/n95-8gb-photo` — a skin cut from two front-on photos of the phone. **The photos are not part
  of this repository.** To build it, put your own at `phones/n95-8gb-photo/source/open.png` (keypad slid
  out, transparent background, 400×600) and `source/closed.png` (closed, on white, 500×650) and run
  `phones\n95-8gb-photo\make-skin.bat`. Other photos need the positions in `compose.py` adjusted.

- `phones/n73-photo` — the Nokia N73 cut from a photo of the phone. **The photo is not part of this
  repository.** Put your own photo (the phone upright on white, 1414×2000, the screen's picture at
  432,289 and 606×811) at `phones/n73-photo/source/photo.webp` and run `phones\n73-photo\make-skin.bat`.
  Its `phone.json` is written by `phones/n73-photo/make-profile.js`.

- `phones/n82-photo` — the Nokia N82 cut from a product picture. **The picture is not part of this
  repository.** Put your own (the phone upright on white, 940×1223, the screen's picture at 280,150 and
  398×528) at `phones/n82-photo/source/n82.webp` and run `phones\n82-photo\make-skin.bat`.
  Its `phone.json` is written by `phones/n82-photo/make-profile.js`.

- `phones/e71-photo` — the Nokia E71 cut from a product picture. **The picture is not part of this
  repository.** Put your own (550×529, white ground, the front view on the left with its 320×240 screen
  at 31,91 and 216×162) at `phones/e71-photo/source/product.png` and run `phones\e71-photo\make-skin.bat`.
  Its `phone.json` is written by `phones/e71-photo/make-profile.js`.

- `phones/n79-photo` and `phones/n86-photo` — cut from product pictures. **The pictures are not part of this
  repository.** Put your own at `source/n79.webp` and `source/n86.webp` (the N86: 906×2000, slid open) and run
  each folder's `make-skin.bat`; the positions are at the top of its `MakeSkin….java`.

`phone.json` for the N95 8GB is written by `phones/n95-8gb-photo/make-profile.js`.

To add another phone: build its image with qembian, create a folder with pictures and a
`phone.json` that names the engine device, and it appears in the phone list. Each phone needs its own
`vncDisplay` and `qmpPort`. `"touch": true` makes the screen a touch screen; `"accel"` in a state is what
the accelerometer reads in that position; `"enterKey"` and `"leaveKey"` are the codes of its slide; `"switches"`
lists things that stay where they are put, such as a lens cover; `"features"` lists what the engine has for the phone
(`sms`, `camera`, `gps`, `bluetooth`, `wlan`, `install`; left out: all of them; `proximity` only counts when it is listed);
`"unlock"` names the key that opens the key lock after the left soft key (left out: `rsk`).

## Develop

```
build.bat      compile into out\classes
test.bat       build and run the unit tests
```

Plain Java 21 and Swing, no third-party libraries. Sources are in `app/src`, tests in `app/test`.

The app can check itself without touching the real mouse:

```
java -cp out\classes nokiaemu.Main n95-8gb-photo --state keypad --selfcheck out\check @wait45,menu,@wait3,end
```

presses the named keys through the window's own event handling and saves a picture after each step.
`@waitN` waits N seconds, `@controls` pictures the control panel, `@state-NAME` slides or turns the phone and
`@call-NUMBER` rings it.

How it fits together: `engine/launch.sh` starts QEMU in WSL with the phone's screen on a local VNC
port and a control (QMP) port. The app connects to both: `rfb/` reads the screen, `qmp/` sends key
events and the modem's battery and message properties. The design notes are in `docs/`.

## Licence

This project's own code is under the MIT licence (see `LICENSE`). qembian, QEMU and the phone
firmware are separate works under their own terms; the files in `engine/patches/` are changes to
qembian and follow qembian's licence. Nokia and N95 are trademarks of their owner; this project is
not affiliated with Nokia.
