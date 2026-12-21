// The work board's content (board.html reads this file every few seconds). s: done | doing | todo | blocked
window.BOARD = {
  updated: "21 Dec 2026, 03:51",
  now: "Working unattended. FM radio done on the N95, 5800 and E71 (tuning and saving stations, no sound). Now: phones calling and texting each other",
  projects: [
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
        { t: "Proximity sensor", s: "blocked", n: "the real N95 8GB has none, so there is nothing to add" }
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
        { t: "Check the basics not yet verified", s: "todo", n: "battery control, sounds, outgoing call, files exchange, TV-out window" }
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
        { t: "Calls, text messages, SIM, battery, sound", s: "done", n: "calls, SIM, clock, files and sound output work; battery always shows full; a text message from the app waits for a rebuilt QEMU (patch 0021)" },
        { t: "Camera and Bluetooth", s: "blocked", n: "Camera says \"Hardware failure\"; the engine has no camera or Bluetooth for this older phone yet" },
        { t: "README section with only what was verified", s: "done" }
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
        { t: "Not checked yet: WPA2 network, video clips, Maps, Symbian .sis, battery level", s: "todo" },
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
        { t: "Give every phone its own number", s: "todo", n: "set in Controls – SIM card; shown to the other phone as the caller" },
        { t: "A small exchange in the app that links the running phones", s: "todo", n: "each phone has its own engine and modem; the app sits between them" },
        { t: "Call from phone A to phone B", s: "todo", n: "dialling B's number on A rings B; answer and hang up pass through both ways" },
        { t: "Text message from phone A to phone B", s: "todo", n: "needs outgoing messages read from A's modem, which is not done yet on any phone" },
        { t: "Check N95 with 5800, both directions", s: "todo" }
      ]
    },
    {
      name: "App installer",
      about: "Pick Java (.jar/.jad) or Symbian (.sis/.sisx) apps on the PC and get them onto the phone.",
      tasks: [
        { t: "Find the quickest way a file can reach a running phone", s: "done", n: "N95 8GB: a Bluetooth push arrives live in Messaging - Inbox and opening it starts the phone's installer (checked). Every phone: files in to-phone/Installs are copied to the phone's memory at its start (checked on all three)" },
        { t: "Installer window: choose files, see what is waiting and what was sent", s: "done", n: "Install apps... in the phone's right-click menu and in Controls: choose or drop .jar, .jad, .sis, .sisx; shows the app's name, version and which S60 edition a Symbian file names; lists waiting and sent files; remove, offer again, move to the other way. Pictured without a phone attached; not yet clicked inside the running app" },
        { t: "Explain the phone's own questions", s: "done", n: "the window says where the file turns up and what to open, the untrusted warning, Software installation - All, and what the phone's 'Expired certificate' means (set the phone's date back), which was met and solved on the N95" },
        { t: "Test: one Java app on the N95 and on the 5800", s: "blocked", n: "N95 8GB: done, a test Java app installed from File mgr. and runs. 5800: blocked by the engine, the phone says 'Unable to open. File type not supported.' and its Application manager lists no installation files. N73 (extra): the installer starts, then crashes while Installing" },
        { t: "Test: one Symbian .sis app on each", s: "blocked", n: "N95 8GB: done, sqlite3_selfsigned.sis from Nokia's SDK installed from the Inbox after the phone's date was set back to 2010 (first answer: Expired certificate). 5800: blocked by the engine, same 'File type not supported' as for Java. N73: not tried" },
        { t: "Engine: make the 5800 and the N73 start and finish their installers", s: "todo", n: "5800: neither .jar nor .sis is recognised as an install file (File manager and Application manager). N73: Installer panics KERN-EXEC 0 during a Java install. When one works, add \"install\" to that phone's features in phone.json and the window drops its warning" },
        { t: "E71: Java app over Bluetooth installs and starts", s: "done", n: "21 Dec: installer ran from the Inbox, app is in Installations" },
        { t: "5800 over Bluetooth: installer starts, then stops with an error", s: "blocked", n: "after the security question the phone's installer crashes (USER 11); engine work needed" }
      ]
    }
  ]
};
