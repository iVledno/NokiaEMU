// The work board's content (board.html reads this file every few seconds). s: done | doing | todo | blocked
window.BOARD = {
  updated: "21 Dec 2026, 22:27",
  now: "Video calls fixed (window for same-PC calls too, shared camera, real error text). 6210 camera works. Next: the 6210's app install, then the E61.",
  projects: [
    {
      name: "Play together: lobbies, voice and video calls",
      about: "Asked 21 Dec: multiplayer with different lobbies, hosted by one player and reached from far away, with real-time voice calling and video calling.",
      tasks: [
        { t: "Lobby server inside the emulator", s: "done", n: "one player hosts (port 6120, optional password); several lobbies with optional keys; up to 64 people, 16 per lobby" },
        { t: "Connect to someone's server and pick a lobby", s: "done", n: "\"Play together...\" in the phone list and in each phone's menu: host, connect, lobby list, who is in with their phones' numbers, chat" },
        { t: "Calls between phones of a lobby", s: "done", n: "checked with two test phones (N95 8GB and 6124 classic), each joined as its own player: dial, ring with the caller's number, answer, hang up" },
        { t: "Texts between phones of a lobby", s: "done", n: "checked: \"Hi\" arrived in the 6124's inbox from the other player's number" },
        { t: "Real-time voice in an answered call", s: "done", n: "PC microphone to the other side and back, 16 kHz, mute buttons. Checked with a made-up tone through the lobby (415 pieces each way in 8 s) and the sound output with silence; not with a real microphone" },
        { t: "Video in an answered call", s: "done", n: "each side can start its webcam in the call window (320x240, 10 a second). 21 Dec, after \"video calling does not work\": calls between two phones on the same PC now open call windows too, one webcam serves both windows, a failed camera shows what ffmpeg reported and asks for the camera again. Checked with ffmpeg's test picture (107 tests); not with a real webcam" },
        { t: "Reach a host from far away", s: "done", n: "\"Ask my router to open the port (UPnP)\" when hosting: opens the port, shows the public address, closes it again on stop. Checked against a made-up router on this PC only, not a real one. Without UPnP: forward the port by hand or use a VPN" },
        { t: "Two real PCs over the internet; windows operated by hand", s: "todo", n: "not checked: needs a second PC and a person at each" },
        { t: "Encryption", s: "done", n: "every connection gets a fresh key (X25519) and is encrypted (AES-GCM); the password is proved, not sent. Tested with a listener in the middle that sees nothing readable" }
      ]
    },
    {
      name: "More phones at once, webcam and microphone",
      about: "Asked 21 Dec: run several phones (also the same model more than once), give each its own number, call and text between them; the PC's webcam as the phone's live camera; the PC's microphone as the phone's.",
      tasks: [
        { t: "Several instances of one phone model", s: "done", n: "done 21 Dec: 'Another one' under every phone in the list switches on a further copy (up to 9), each with its own memory, card, files folder and settings; checked with two N73s on test engines" },
        { t: "A number for each instance", s: "done", n: "done: every copy has its own number (second N95 0722100095 ...), changeable in Controls - SIM card" },
        { t: "Calls and texts between any open instances", s: "done", n: "call checked between two N73 copies (first dials, second rings with the caller's number); texts use the same exchange as before" },
        { t: "Live picture from the PC's webcam in the phone's Camera", s: "done", n: "done 21 Dec (engine patch 0036): Controls - Camera - 'The phone's camera sees this PC's webcam, live'. Viewfinder moves (about 8 pictures a second), a photo is what the webcam saw. Needs ffmpeg; restart the phone once the first time. Checked on N95 and 5800 test phones with a moving test pattern, not the real webcam" },
        { t: "Live picture faster (it felt sluggish)", s: "done", n: "21 Dec: 15 pictures a second instead of about 7, nothing buffered (engine patch 0038, app and feeder). Measured on the 6124 test phone with a moving test pattern: about 14 different screens a second. In all five camera phones' images. Restart the app and the phone to get it" },
        { t: "PC microphone as the phone's microphone", s: "blocked", n: "looked at 21 Dec: the phones record sound through their signal-processor chip, which the engine does not have (same reason clips have no sound). The engine's sound part only plays. Today: the microphone can be recorded during a call (Controls - Calls)" }
      ]
    },
    {
      name: "Nokia 6210 Navigator",
      about: "Asked 21 Dec with a picture. Type RM-367, firmware 05.501 (S60 3rd Edition FP2, 240x320, slide, GPS). In the phone list since 21 Dec; calls, texts, GPS, Bluetooth, radio and camera work.",
      tasks: [
        { t: "Phone picture cut from the photo you sent", s: "done", n: "plain enlargement, ground and shadow cut away, screen blanked" },
        { t: "Firmware unpacked and taken into the engine", s: "done", n: "your download (RM-367 05.501); only the flash files were unpacked, nothing was run" },
        { t: "Engine model made from the N79's", s: "done", n: "engine patch 0040: no WLAN, Bluetooth drivers, a larger image (the firmware is 68 MB), the 6121's display block size (the N79's crashed the window server) and its SIM settings" },
        { t: "Boots to the home screen with 3G and signal", s: "done", n: "first-start questions, then home, in under two minutes" },
        { t: "Keys: soft keys, Menu, Clear, Call, End, scroll key, keypad", s: "done", n: "the blue Navigator key and the camera key have no code yet. The phone locks its keys when left alone: Unlock, then the right soft key (\"Unlock keys\" in the phone menu)" },
        { t: "Calls in and out", s: "done", n: "incoming rings with the number, answer, hang up; a dialled call connects" },
        { t: "Text message in", s: "done", n: "envelope on the home screen. Sending not tried" },
        { t: "Battery bars follow Controls", s: "done" },
        { t: "GPS position", s: "done", n: "GPS data - Position shows the position given to the engine. Maps and the compass not tried" },
        { t: "Bluetooth on, file offered", s: "done" },
        { t: "FM radio tunes and seeks", s: "done", n: "needed the newer tuner interface (as the 5800). No sound" },
        { t: "Camera", s: "done", n: "viewfinder and photos (2048x1536) on a test engine. Cause of the black screen: the app opens a second camera handle and waits for its confirmation before the first is switched on; ours confirmed it too late (engine patch 0041). Video clips not tried" },
        { t: "Install apps, Maps, compass, sound", s: "todo", n: "not tried yet" },
        { t: "Phone window, setup script, README", s: "done", n: "phones/6210n-photo, engine/setup-6210.sh; key areas checked against the picture, the window itself not operated" }
      ]
    },
    {
      name: "Nokia E61",
      about: "Asked 21 Dec with a picture. Firmware RM-89 3.0633.09.04 (S60 3rd Edition, 320x240 screen, full keyboard). In the phone list since 21 Dec; calls work only on the Silent profile so far.",
      tasks: [
        { t: "Firmware unpacked and taken into the engine", s: "done" },
        { t: "Engine model checked against this firmware", s: "done", n: "the engine's draft model is for exactly this firmware version" },
        { t: "First phone image built", s: "done" },
        { t: "Boots to the home screen", s: "done", n: "the SIM was refused at first; fixed with the N73's SIM settings (engine patch 0039). First-start questions, then home, in about two minutes" },
        { t: "Keys mapped (keyboard, soft keys, call, end, menu, joystick)", s: "done", n: "letters, digits (blue arrow), \", ;\" and \". :\", Shift, Chr (symbol table), soft keys, Menu, Call, End, joystick checked. The codes of the \"( &\", \") /\" and \"@ '\" keys are not found: they write [ and ] and open the symbol table. The e-mail key does nothing" },
        { t: "Phone window from the picture you sent", s: "done", n: "cut out along the measured outline, plain enlargement (no AI needed, the picture is large); the PREVIEW marks stay (I do not remove watermarks). Key areas checked against the picture; the window itself not operated" },
        { t: "SIM in, signal bars shown", s: "done" },
        { t: "Text message in", s: "done", n: "\"1 new message\", opens with the sender's number. Sending not tried" },
        { t: "Calls on the Silent profile", s: "done", n: "incoming: number shown, Call answers, End hangs up; dialled call connects" },
        { t: "Calls with a ringing profile", s: "blocked", n: "the phone stops reacting when a call comes in while the ringing tone plays; every program sits idle, the cause is not found. Until then: Power key - Silent" },
        { t: "Battery bars follow Controls", s: "done" },
        { t: "Typing from the PC keyboard", s: "done" },
        { t: "Bluetooth", s: "blocked", n: "tried 21 Dec with the E71's chip-driver stand-in: the E61's older Bluetooth software starts talking to it, then stops (panic E32USER-CBase 45 after the second vendor command). Taken out again so the phone stays stable; needs its own handling" },
        { t: "WLAN, install apps", s: "todo", n: "not tried yet" },
        { t: "In the phone list, README and setup script", s: "done", n: "engine/setup-e61.sh, engine patch 0039, README section" }
      ]
    },
    {
      name: "Nokia 6124 classic",
      about: "Asked 21 Dec with a picture. Its own firmware (RM-422) is not in the Nokia folder; its twin, the 6121 classic (RM-308 v05.11, S60 3rd Edition FP1, 240x320), is, so the phone runs that software. Goal: the same features as the other phones.",
      tasks: [
        { t: "Firmware unpacked and taken into the engine", s: "done", n: "RM-308 05.11: core + language pack (Baltic set, English included); archive only unpacked, nothing run" },
        { t: "Engine model made (from the E71's, same chip family)", s: "done", n: "nokia-6121c-rm308: 240x320 upright screen, no WLAN, no GPS, 2 MP camera, Bluetooth" },
        { t: "First phone image built", s: "done", n: "built on the first try (engine patch 0037)" },
        { t: "Boots to the home screen", s: "done", n: "first-start questions, then the home screen with 3G shown; about 1.5 minutes" },
        { t: "Keys mapped (keypad, soft keys, call, end, menu, clear)", s: "done", n: "soft keys, Menu, Clear, Call, End, scroll key, keypad; checked by keys on a test engine" },
        { t: "Phone window from the picture you sent, with pressable keys", s: "done", n: "cut out, enlarged 4x, screen fitted; in the phone list as Nokia 6124 classic" },
        { t: "SIM in, network shown; calls and texts", s: "done", n: "SIM and network shown; an incoming call rings, answers and ends; an incoming text lands in the Inbox. Sending a text from the phone not tried" },
        { t: "Camera (with the live webcam), Bluetooth, FM radio", s: "done", n: "all three work on a test engine: viewfinder, photo and live picture (test pattern); Bluetooth on and a file received; Radio seeks and finds 88.5 MHz (no sound)" },
        { t: "Install apps, files, clock, battery", s: "done", n: "a Java app sent over Bluetooth installs and shows in My own; battery level shows in the bars. A Symbian .sis and the next-start route not tried" },
        { t: "In the phone list, README and setup script", s: "done", n: "done: phone list, README section, engine/setup-6124.sh" },
        { t: "Phone picture without the AI enlarger", s: "done", n: "you said the picture looked AI-made: now your own picture, only enlarged smoothly. Same for the N95 8GB. No bigger face-first press picture was found online" },
        { t: "Sound; sending texts; Symbian app install; the phone window tried by hand", s: "todo", n: "not checked yet" },
        { t: "Picture: the grey shadow around the phone removed", s: "done", n: "21 Dec: the cut-out had kept the photo's drop shadow on the right and bottom; it is cut away now, with the silver rim kept" }
      ]
    },
    {
      name: "Nokia N95 8GB",
      about: "The first phone. Real firmware 35.0.001 (Symbian 9.2) in a photo skin.",
      tasks: [
        { t: "Firmware boots to the home screen", s: "done", n: "engine qembian in WSL2; menus and built-in apps run" },
        { t: "Photo skin, three slide positions", s: "done", n: "closed, keypad open, landscape; every key clickable and on the PC keyboard" },
        { t: "Calls in both directions", s: "done", n: "ring, answer, hold, hang up; the other side's voice spoken by Windows" },
        { t: "Incoming text messages", s: "done", n: "any sender and text while the phone runs" },
        { t: "Battery level, charger, SIM in/out, network name", s: "done", n: "SIM and network name apply at the next start" },
        { t: "Sound, clock, phone state save/restore, screenshots", s: "done" },
        { t: "Internet through the PC (packet data)", s: "done", n: "needs an access point called \"internet\" on the phone" },
        { t: "Camera – photos, back camera", s: "done", n: "viewfinder, settings, 5 MP JPEG from a picture in phone-files/camera" },
        { t: "Camera – video clips", s: "done", n: "640x480 MP4 down to 3GP; no sound (needs the DSP chip)" },
        { t: "Camera – front camera", s: "done", n: "320x240, mirrored, picture from phone-files/camera-front" },
        { t: "GPS fix at a place you choose", s: "done", n: "Controls – GPS position, applies at the next start" },
        { t: "Maps and 3D graphics", s: "done", n: "OpenGL ES drawn in software; globe only, Nokia's map servers are gone" },
        { t: "Bluetooth – switch on, find and pair \"My PC\"", s: "done" },
        { t: "Bluetooth – send files phone to PC and PC to phone", s: "done", n: "phone-files/bluetooth and phone-files/bluetooth-send" },
        { t: "WLAN – search, connect (open and WPA2), go online", s: "done", n: "virtual networks from phone-files/wlan-networks.json" },
        { t: "TV-out window and files exchange", s: "done" },
        { t: "Upscale the two new photos and compare with the current skin", s: "done", n: "result: upscaled, both new photos are sharper than the current skin (pencil and C key symbols are readable); the closed one with the map is the best" },
        { t: "New skin, closed and landscape: from the closed photo (map)", s: "done", n: "the pictured map screen is replaced by the live screen" },
        { t: "New skin, keypad open: closed photo on top, keypad from the open photo", s: "done", n: "keypad lettering redrawn (the upscaler garbles small letters)" },
        { t: "Key positions checked on the new skin", s: "done", n: "every key area sits on its key (checked with an overlay); not yet clicked through in the app window" },
        { t: "Power key: short press opens the profile list", s: "done", n: "F4 shows Switch off!, General, Silent, Meeting, Outdoor, Pager" },
        { t: "Power key: Switch off, and the app notices the phone is off", s: "done", n: "the phone shuts down and the engine ends" },
        { t: "SIM out / in from Controls in one step", s: "done", n: "the card sits under the battery on the real phone; the switch now takes the battery out, changes the card and starts the phone again. A removal with the phone staying on is not possible: the firmware ignored the notices tried. The new dialog is not yet clicked in the app window" },
        { t: "SIM removal without any restart", s: "blocked", n: "not possible on the real phone either (SIM under the battery); would need the firmware's own SIM-change notice decoded" },
        { t: "FM radio: find how the Radio app talks to the tuner", s: "done", n: "done: a virtual tuner sits behind the phone's tuner library (engine patch 0029); no headset needed" },
        { t: "FM radio: stations (no sound)", s: "done", n: "search finds stations, Save station keeps them; your own list in phone-files/radio-stations.txt. Sound is not possible: it needs the phone's signal-processor chip" },
        { t: "Proximity sensor", s: "blocked", n: "the real N95 8GB has none, so there is nothing to add" },
        { t: "Remove the drawn skins", s: "done", n: "every phone is shown only as its photograph; the drawn N95 8GB and 5800 are gone from the phone list and the project" },
        { t: "FM radio sound", s: "todo", n: "the tuner works on N95, 5800, E71, N82 but is silent" }
      ]
    },
    {
      name: "Nokia 5800 XpressMusic",
      about: "Touch-screen phone, firmware 31.0.101 (Symbian 9.4, S60 5th Edition).",
      tasks: [
        { t: "Firmware boots through first start to the home screen", s: "done" },
        { t: "Touch screen with the mouse; photo skin and drawn skin", s: "done" },
        { t: "Keys: Call, Menu, End, volume, camera key, lock switch (L)", s: "done" },
        { t: "SIM recognised, network shown", s: "done", n: "engine patch 0015" },
        { t: "Incoming call: ring, answer, mute, hold, end", s: "done" },
        { t: "Incoming text message reaches the Inbox", s: "done", n: "engine patches 0015 and 0016 (SIM service table)" },
        { t: "Screen turns when the phone is turned", s: "done", n: "engine patch 0017; touch follows" },
        { t: "A tap wakes the screen after the light times out", s: "done", n: "engine patch 0018: the phone needed its proximity driver" },
        { t: "Proximity driver speaks the phone's real protocol", s: "done", n: "decoded from prxssy.dll: control 2/3/0, requests 0 and 1" },
        { t: "\"Something covers the sensor\" switch in Controls", s: "done", n: "in a call the phone turns its light off and back on; checked on the test engine, not yet clicked in the app window" },
        { t: "Power key: short press opens the menu", s: "done", n: "F4 shows Switch off!, Lock screen and keys, General, Silent, Meeting, Outdoor, Pager, Offline" },
        { t: "Power key: choosing a profile and Switch off", s: "done", n: "Outdoor became the profile; Switch off shut the phone down and the engine ended (the app then says the phone was switched off)" },
        { t: "SIM out / in from Controls in one step", s: "done", n: "same switch and restart as on the N95; not yet clicked in the app window" },
        { t: "Camera: find how this firmware's Camera app reaches the sensor", s: "done", n: "the camera key now starts cameraapp.exe (the full-press key was missing in the engine), which crashes: Nokia's camera server has no hardware. This Camera app is a newer one than the N95's and talks to the camera through the newer interface (MCameraObserver2, advanced settings, snapshot), so the N95 replacement has to be extended, not just reused" },
        { t: "Camera: extend our replacement camera to the newer interface", s: "done", n: "our camera now speaks the newer interface (events, picture buffers, settings, image processing, snapshot, direct viewfinder); built into the 5800 ROM at 0x80200000" },
        { t: "Camera: viewfinder and photos (3.2 MP back camera)", s: "done", n: "checked on the test phone: Camera opens with the live picture; the capture key focuses and takes a 2048x1536 photo, shown on the after-capture screen" },
        { t: "Camera: video clips", s: "done", n: "checked on the test phone: video mode, a 640x352 MP4 clip recorded and stopped, preview of its first frame, clip copied to the PC folder. No sound in clips (as on the N95)" },
        { t: "Camera: front camera", s: "done", n: "Options, Use secondary camera: portrait screen, mirrored picture, a 320x240 photo taken and shown, video mode opens (checked on the test phone; a clip with it was not tried)" },
        { t: "Camera: in the app (Controls text, camera folders), README, engine patch 0023", s: "done", n: "menus over the viewfinder keep their own shadow; the N95 camera was rechecked with the shared code (viewfinder and photo)" },
        { t: "GPS: positioning plug-in with a fix you choose", s: "done", n: "the phone's two GPS plug-ins now lead to our receiver (same one as the N95). Checked on the test phone: Location, GPS data, Position shows the latitude and longitude given at start" },
        { t: "GPS: Controls position, Maps, README, engine patch 0024", s: "done", n: "GPS position control shown for the 5800; Maps starts and shows its map view, then Nokia's terms screen (left for the user to accept, nothing behind it checked)" },
        { t: "Maps opens and shows the position", s: "todo", n: "needs the software OpenGL ES built for this phone" },
        { t: "Bluetooth: driver stand-in so the phone can switch it on", s: "done", n: "the N95's chip driver stand-in plus the newer driver's extra requests (engine patch 0028)" },
        { t: "Bluetooth: pair with \"My PC\", files both ways", s: "done", n: "pairs with \"My PC\"; note58.txt PC to phone, a Gallery photo phone to PC" },
        { t: "WLAN: driver stand-in and feature flag", s: "done", n: "Wireless LAN is in Connectivity; the 5800 needed its own driver variant (buffer layout between the N95 and newer phones)." },
        { t: "WLAN: search, connect, browse", s: "done", n: "Both test networks connect (open and WPA2 with the key nokiaemu); a page from the internet was shown. One test page closed the phone browser. Engine patch 0025. N95 WLAN re-checked with the changed driver." },
        { t: "FM radio (no sound)", s: "done", n: "Music - Radio: the automatic scan found and saved all 7 stations, next/previous step through them" },
        { t: "Check the basics not yet verified", s: "todo", n: "battery control, sounds, outgoing call, files exchange, TV-out window" },
        { t: "Message-centre number set from the start", s: "blocked", n: "researched 21 Dec: the phone reads the centre from the SIM in two steps (count, then records); the record layout is not decoded yet. Until then enter it once in Messaging - Settings - Text message, as with a blank SIM" },
        { t: "Sound in video clips", s: "todo", n: "clips record without sound" }
      ]
    },
    {
      name: "Nokia N73",
      about: "Third phone, built by a separate session, with the photo you sent as its skin.",
      tasks: [
        { t: "Firmware on the PC", s: "done", n: "you provided RM-133 v4.08 and RM-132 v3.07 (.rar; the .exe is not run)" },
        { t: "Photo skin: upscale the photo and cut the phone out", s: "done", n: "white/red N73 cut from the photo, 240x320 live screen" },
        { t: "Every key clickable and on the PC keyboard", s: "done", n: "all keys act on the phone (README, N73 table)" },
        { t: "Unpack the firmware and import it into the engine", s: "done", n: "the engine already has an N73 model (nokia-n73-rm133)" },
        { t: "Build the phone image and boot to the home screen", s: "done", n: "home screen about 1.5 min after starting (engine patch 0019)" },
        { t: "Calls, text messages, SIM, battery, sound", s: "done", n: "calls, SIM, clock, files and sound output work; battery always shows full" },
        { t: "Incoming text messages", s: "done", n: "checked 21 Dec with the rebuilt engine: '1 new message', opens with sender and text; the Controls panel now offers it for the N73" },
        { t: "Camera: viewfinder and photo", s: "todo", n: "the phone says 'Hardware failure'; needs the camera stand-in adapted to this older firmware" },
        { t: "Bluetooth: on, pair, files both ways", s: "todo", n: "needed to get apps onto the phone" },
        { t: "Install a Java app", s: "done", n: "installs from File manager - Installed files and starts (engine patch 0033)" },
        { t: "Battery level shown on the phone", s: "done", n: "21 Dec: bars follow the slider (1 bar at 15 %, full at 100 %, running bars on the charger). The N73 needs a count of the parts in the modem's battery message; newer phones ignore it (engine patch 0035, QEMU)" },
        { t: "Operator name and signal bars", s: "todo" },
        { t: "FM radio", s: "todo" },
        { t: "README section with only what was verified", s: "done" },
        { t: "Camera", s: "todo", n: "answers 'Hardware failure': no stand-in camera for this older phone yet" }
      ]
    },
    {
      name: "Nokia E71",
      about: "Fourth phone (asked for 20 Dec, night): keyboard phone, firmware RM-346 (Symbian 9.2, S60 3rd Edition FP1), with the photo you sent as its skin.",
      tasks: [
        { t: "Firmware on the PC", s: "done", n: "you provided RM-346 v100, v200, v210 (.rar) and v300 (.exe, not run); v210.2 is being unpacked" },
        { t: "Engine model: import the firmware, build the image", s: "done", n: "v200.21.118 (your .rar) imported and built. The v300 .exe is an installer and was not run." },
        { t: "Boot to the home screen", s: "done", n: "Boots to the home screen on the test engine after the region, date and time questions (fix: line endings of the drive table)." },
        { t: "Photo skin: upscale the photo, cut the phone out, 320x240 live screen", s: "done", n: "Front view cut from your picture, enlarged 4x, white ground removed; the key lettering (letters, digits, Ctrl, Chr) is drawn again from a font because the enlarger blurred it. In the app phone list." },
        { t: "Keys: the whole QWERTY keyboard, soft keys, navigation, one-touch keys", s: "done", n: "All letter keys, Fn, Shift, Chr, space, Enter, backspace, selection keys, Call, End, navigation, Home, Calendar, Contacts, E-mail work. The key marked ? ! is not clickable: no key code was found for it on this firmware." },
        { t: "Typing with the PC keyboard", s: "done", n: "Letters, capitals (Shift then letter), digits and . , apostrophe @ ; - # ! + * ? % ( ) = : go into the open text box. Checked with engine key commands in a text message; / has no key on this firmware." },
        { t: "SIM, calls, text messages", s: "done", n: "SIM in: normal profile, 3G shown (network shown as 001 01). Incoming call rings and is answered; dialling out connects; End ends it. Incoming text message arrives and opens with sender and text. Charger shows; the battery level does not." },
        { t: "WLAN: search, connect, browse", s: "done", n: "new driver dialect for this firmware; finds both test networks, the open one loaded a web page. The WPA2 one was not joined in the check" },
        { t: "Bluetooth: on, search, pair, files both ways", s: "done", n: "two driver fixes (reads without a length, one packet per read); note.txt PC to phone, a Gallery picture phone to PC" },
        { t: "Camera: viewfinder and photo", s: "done", n: "photo saved on the memory card; video clips and front camera not tried" },
        { t: "GPS: position you choose", s: "done", n: "GPS data shows the latitude/longitude from Controls; Maps not opened" },
        { t: "Install a Java app over Bluetooth", s: "done", n: "installer ran from the Inbox, the app is in Installations and starts" },
        { t: "Engine patch 0027, setup script, README", s: "done" },
        { t: "FM radio (no sound)", s: "done", n: "Media - Radio: search found 88.50 and 91.30 MHz" },
        { t: "WLAN: join the WPA2 network", s: "todo", n: "the open network is verified; the one with a key was only listed" },
        { t: "Camera: video clip and front camera", s: "todo" },
        { t: "Maps: open and jump to the GPS position", s: "todo" },
        { t: "Install a Symbian .sis app", s: "done", n: "checked 21 Dec on a test engine: installs from File mgr. - memory card - Installs (set Software installation to All first, as on the real phone)" },
        { t: "Battery level and charger shown on the phone", s: "done", n: "21 Dec: bars beside the battery sign go 1 / 4 / 7 at 15 / 55 / 100 %" },
        { t: "Clock from the PC, sound, file exchange checked on this phone", s: "todo" },
        { t: "Calls and texts with another running phone", s: "todo" },
        { t: "README and app profile", s: "done", n: "README section, engine/setup-e71.sh, engine patch 0026, phones/e71-photo. Opened once in the app window by the self-check." }
      ]
    },
    {
      name: "Typing with the PC keyboard",
      about: "When a text box is open on the phone, letters typed on the PC go into it.",
      tasks: [
        { t: "N95: the firmware accepts letter keys directly", s: "done", n: "letters, capitals (through Caps Lock; Shift opens the phone's edit menu), . , / - ; ' = ? : @ < > _ + and Enter all arrive in a text box" },
        { t: "Digits inside text: hold the digit key, as on the real phone", s: "done", n: "a short press still multi-taps letters, as on the real keypad" },
        { t: "5800: letter keys, capitals, symbols, Backspace, arrows", s: "done", n: "typed into the region search box on a test phone; digits multi-tap there too, hold for the digit" },
        { t: "App: letters typed on the PC go to the phone as text; paste with Ctrl+V", s: "done", n: "letters and punctuation go to the phone as text; Ctrl+V types the clipboard; letter shortcuts for phone keys are now Ctrl+letter (Ctrl+C camera, Ctrl+L lock). 61 tests pass" },
        { t: "N73: the same", s: "doing", n: "handed to the N73 session with the method; it adds it once its phone reaches a text box" },
        { t: "Check in the app window: Messaging, Contacts, browser address box", s: "todo", n: "so far the keys were sent to test phones directly; typing in the app window itself is not tried yet" }
      ]
    },
    {
      name: "Phones talk to each other",
      about: "Two phones running at the same time call and text one another.",
      tasks: [
        { t: "Give every phone its own number", s: "done", n: "Controls - SIM card - This phone's number; default 0722 + model (N95 0722000095, 5800 0722005800, E71 0722000071)" },
        { t: "Exchange that links the open phones", s: "done", n: "unit-tested: dial, ring, answer, hang up, reject, busy, switched off, numbers written differently" },
        { t: "Engine: outgoing call waits for the other phone to answer", s: "done", n: "new modem command 'wait' (engine patch 0030)" },
        { t: "Engine: text messages the phone sends", s: "done", n: "the modem takes the text, confirms it the way the phone expects (found in the phone's own code), and keeps it for the app; the phone shows it in Sent" },
        { t: "Open several phones at once", s: "done", n: "right-click - Open another phone...; starting one no longer stops the others" },
        { t: "Call N95 -> 5800", s: "done", n: "5800 rings showing 0722000095, answers, both in call, N95 hangs up, both end" },
        { t: "Call 5800 -> N95", s: "done", n: "N95 rings showing 0722005800, answers, 5800 ends the call, both end" },
        { t: "Text N95 -> 5800", s: "done", n: "'Ho' arrived in the 5800 Inbox from 0722000095" },
        { t: "Text 5800 -> N95", s: "done", n: "arrived in the N95 Inbox from 0722005800" },
        { t: "Try it through the app windows themselves", s: "todo", n: "the checks ran on test engines with the same exchange code, not by clicking in the phone windows" },
        { t: "E71 and N73 in calls and texts with the others", s: "todo" },
        { t: "SIM supplies the message centre number", s: "todo", n: "today each phone asks for it once before its first text; any number works" },
        { t: "Voice between the phones", s: "blocked", n: "call audio goes through the phones' signal-processor chip, which is not emulated" },
        { t: "Calls and texts checked with the E71, N73 and N82", s: "todo", n: "so far only N95 8GB and 5800, both directions" }
      ]
    },
    {
      name: "App installer",
      about: "Pick Java (.jar/.jad) or Symbian (.sis/.sisx) apps on the PC and get them onto the phone.",
      tasks: [
        { t: "Find the quickest way a file can reach a running phone", s: "done", n: "N95 8GB: a Bluetooth push arrives live in Messaging - Inbox and opening it starts the phone's installer (checked). Every phone: files in to-phone/Installs are copied to the phone's memory at its start (checked on all three)" },
        { t: "Installer window: choose files, see what is waiting and what was sent", s: "done", n: "Install apps... in the phone's right-click menu and in Controls: choose or drop .jar, .jad, .sis, .sisx; shows the app's name, version and which S60 edition a Symbian file names; lists waiting and sent files; remove, offer again, move to the other way. Pictured without a phone attached; not yet clicked inside the running app" },
        { t: "Explain the phone's own questions", s: "done", n: "the window says where the file turns up and what to open, the untrusted warning, Software installation - All, and what the phone's 'Expired certificate' means (set the phone's date back), which was met and solved on the N95" },
        { t: "Test: one Java app on the N95 and on the 5800", s: "done", n: "N95 8GB from File mgr., 5800 from the Bluetooth Inbox and from File mgr., N73 from File manager: installed and runs" },
        { t: "Test: one Symbian .sis app on each", s: "done", n: "sqlite3_selfsigned.sis installed on all five phones (phone date set back, its certificate is from 2010). 21 Dec: E71 and N82 from File mgr. - Installs; the E71 first needs Software installation set to All, as a real one does" },
        { t: "Engine: make the 5800 and the N73 start and finish their installers", s: "done", n: "5800: memory card size (patch 0031). N73: kernel fix (patch 0033). Both checked on test engines" },
        { t: "E71: Java app over Bluetooth installs and starts", s: "done", n: "21 Dec: installer ran from the Inbox, app is in Installations" },
        { t: "5800 over Bluetooth: installer starts, then stops with an error", s: "done", n: "was the memory-card-size crash, fixed by patch 0031" },
        { t: "Fix the 5800 installer", s: "done", n: "cause: a mistake in the 5800's own firmware - its 'install to which memory' list crashes while a drive has 1000-1023 MB free, and the empty card was exactly 1 GB. Card is now 1900 MB (old cards are enlarged with their files kept, engine patch 0031). Java app: 'Installation complete' and it runs. Symbian app: installs (phone date set back for its 2010 signature)" },
        { t: "Fix installing on the N73", s: "done", n: "21 Dec: a Java app and a Symbian app install from File manager - Installed files, and the Java app starts. Cause of the old hang: the phone's Java manager started a helper thread and only then began waiting for its 'ready' signal; in the emulator the helper ran first and the signal was lost. Fixed in the engine's kernel (patch 0033)" },
        { t: "5800: open app files from File manager", s: "done", n: "21 Dec: a Java app and a Symbian app start their installers from File mgr. - Installed files; the Java one ended with 'Installation complete'. Cause of 'File type not supported': the engine's kernel wrote an old 'empty' length back over the file data the memory card driver had just delivered, so File manager never saw the first bytes of any file. Fixed in the kernel (engine patch 0034)" },
        { t: "Test: .jad + .jar pair and a .sisx file", s: "done", n: "N95 8GB: the .jad beside its .jar opens the installer and installs; a .sisx opens the installer like a .sis" },
        { t: "Test: Java app opened from File manager on the E71 and N82", s: "done", n: "both open the installer from File mgr. - Installs; on the N82 it installed to the end" },
        { t: "N73, E71, N82 images rebuilt with the kernel fix 0034", s: "done", n: "all three boot to the home screen and ring on an incoming call" }
      ]
    },
    {
      name: "Nokia N82",
      about: "Asked 21 Dec: add the N82 from the firmware in the Nokia folder, with the product photo as its skin.",
      tasks: [
        { t: "Find the N82 firmware in Downloads\\Nokia N95 and identify it", s: "done", n: "RM-313; three versions in the folder (20, 30, 31); used the newest, 31.0.016: core .C0R, language .v05, user area .fpsx" },
        { t: "Unpack the firmware files into roms/ (kept out of git)", s: "done", n: "plain .rar, unpacked into roms/RM-313 (not in git)" },
        { t: "Engine model nokia-n82: start from the N95 8GB model", s: "done", n: "the N95 8GB's model with an upright 240x320 panel" },
        { t: "Import the firmware and build the phone image", s: "done", n: "built on the first try; its camera, GPS and radio files are the same as the N95 8GB's" },
        { t: "Boot: get past the kernel start and the start-up animation", s: "done" },
        { t: "Boot: reach the home screen", s: "done", n: "about a minute and a half; region, date and time asked once" },
        { t: "Photo skin: upscale your photo and cut the phone out", s: "done", n: "your product picture, four times larger, white ground removed" },
        { t: "Photo skin: live screen placed exactly on the photo's display", s: "done", n: "screen at 48,83 of the picture; checked on the picture only, not yet in the app window" },
        { t: "Keys: number pad, soft keys, call/end, menu, C, navigation pad", s: "done", n: "29 keys placed on the picture (checked with an overlay); codes are the N95's" },
        { t: "Keys: side keys (camera, volume, gallery) and power key", s: "done", n: "on the PC keyboard: C camera, G gallery, + - volume, F4 power" },
        { t: "Typing with the PC keyboard", s: "todo", n: "uses the N95 key map; not tried on this phone" },
        { t: "SIM card and operator name", s: "doing", n: "SIM in works (3G shown); the network name does not show on the home screen" },
        { t: "Calls in and out", s: "doing", n: "incoming call rings, answers and ends; dialling out not tried" },
        { t: "Text messages in and out", s: "doing", n: "incoming message arrives and opens; sending not tried" },
        { t: "Camera: viewfinder and photo", s: "done", n: "camera key opens it, viewfinder and a 2592x1944 photo; the sideways screen needed a fix (the picture was cut off at 240 pixels). Video and front camera not tried" },
        { t: "GPS: position you choose", s: "done", n: "GPS data shows the chosen position; Maps not tried" },
        { t: "WLAN: search, connect, browse", s: "doing", n: "WLAN wizard lists both test networks; connecting not tried" },
        { t: "Bluetooth: on, pair with My PC, files both ways", s: "doing", n: "switches on and receives a file from the PC; pairing and sending from the phone not tried" },
        { t: "FM radio: tune and save stations (no sound)", s: "doing", n: "Visual Radio opens with the tuner; scan and saving not tried on this phone" },
        { t: "Screen rotation", s: "doing", n: "the Camera turns the screen and the phone picture can be turned with it (right-click - Turned on its side); turning by the motion sensor not tried" },
        { t: "Install a Java app over Bluetooth", s: "done", n: "sent over Bluetooth, installer ran to 'Installation complete', app is in Applications" },
        { t: "Files exchange, clock, battery, sound", s: "todo" },
        { t: "Setup script engine/setup-n82.sh and engine patch", s: "done", n: "engine/setup-n82.sh, engine patch 0032" },
        { t: "Phone profile in the app, README section with only what was verified", s: "doing", n: "profile and README section written; the app window was not opened with this phone yet" },
        { t: "Keys lock by themselves after a while", s: "todo", n: "the phone's own autolock setting is on by default; unlock with left selection key then *. Could be switched off for new phones" },
        { t: "Outgoing call, sending a text, battery level", s: "done", n: "checked 21 Dec on the test engine: dialled call connects and ends, a text is sent (the phone asks once for a message centre number), the battery bars follow the slider" },
        { t: "Message-centre number set from the start", s: "blocked", n: "same as the 5800: needs the SIM record layout; enter it once in Messaging settings" },
        { t: "Operator name on the home screen", s: "blocked", n: "checked 21 Dec: the N95 8GB does not show it either, so it is not an N82 fault; cause not found" }
      ]
    },
    {
      name: "Ready for GitHub",
      about: "Asked 21 Dec: prepare the project to be put on your GitHub account. Nothing was uploaded; no repository was created.",
      tasks: [
        { t: "No firmware, photos or phone files in the project's history", s: "done", n: "checked every file of all 59 commits: only code, scripts, docs and engine patches (123 files)" },
        { t: ".gitignore covers firmware, photos, phone files, settings and build output", s: "done", n: "roms/, *.C0R, *.fpsx, phone-files/, settings/, out/, screenshots/, every phone's source/ and art/" },
        { t: "No private paths or addresses inside the files", s: "done", n: "only the licence names you as the copyright holder (iVledno)" },
        { t: "Licence and credit to the engine", s: "done", n: "MIT licence file; README credits qembian (MIT) and says the engine patches follow its licence" },
        { t: "README opens with all five phones and what is not included", s: "done" },
        { t: "Fix: two engine patches lost their Windows line ends when downloaded", s: "done", n: "would have stopped the E71 and N82 from starting on a fresh copy; now stored byte for byte" },
        { t: "Your e-mail address is in every commit (author line)", s: "done", n: "done 21 Dec: the project is on GitHub as iVledno/NokiaEMU with the commit address you chose; every finished step is pushed" },
        { t: "Create the repository on GitHub and upload", s: "done", n: "done 21 Dec: the project is on GitHub as iVledno/NokiaEMU with the commit address you chose; every finished step is pushed" }
      ]
    }
  ]
};
