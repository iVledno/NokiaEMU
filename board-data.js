// The work board's content (board.html reads this file every few seconds). s: done | doing | todo | blocked
window.BOARD = {
  updated: "22 Dec 2026, 18:37",
  now: "22 Dec, evening: four of the six jobs are finished or nearly so. Done on test phones: the message centre number (all ten phones), the video picture check, and the untried features of the E71, N82 and 6124. Still running: the home screen lost at start, the radio sound (last phones) and sound recording. Then all ten phones are built once and tested again; until then your phones are unchanged.",
  projects: [
    {
      name: "Now: the next build of all ten phones",
      about: "What is being worked on this afternoon. Everything here goes into the phones together, in one build.",
      tasks: [
        { t: "Clips with sound on the N95 8GB and N82", s: "doing", n: "finished and confirmed by a second check, a rare sound format (wideband AMR) included; waits for the build" },
        { t: "Video picture when a phone is turned", s: "doing", n: "second check passed on the N86, N79, 6210 and 5800 (before: stripes in 3 of 40 turns, now none); large clips on the 5800 play at normal speed; waits for the build" },
        { t: "Home screen lost at a slow start", s: "doing", n: "fix written for all ten phones and held against a 30-second delay, but on the E61 a call can go wrong with it after a hung sound file, and one N95 test contradicts another: both being settled" },
        { t: "Message centre number from the SIM", s: "doing", n: "all ten phones send their first text without asking, on test engines; a number you typed yourself stays; waits for the build" },
        { t: "Sound of the FM radio", s: "doing", n: "a station can be given a sound file of yours, heard while the phone is tuned to it. N73, E71 and N82 play it; the last phones are being tested" },
        { t: "AMR sound files on the E61 and N73", s: "doing", n: "they sound and end properly on test engines; waits for the build" },
        { t: "Microphone: sound in recordings and clips", s: "doing", n: "recording works on the first test phones (a test tone instead of a microphone); more phones being tried. Your real microphone stays off until you switch it on" },
        { t: "Lost sound and volume keys (E71, 6124, N82, N95 8GB)", s: "doing", n: "found today: the E71 and 6124 lost about a fifth of all music, and on all four the volume keys did nothing. Both fixed on test engines; waits for the build" },
        { t: "Gallery photos on the N82 and N95 8GB; Music player on the 6124", s: "doing", n: "found today: photos showed as crossed-out icons and the 6124 player closed itself. Both fixed on test engines; waits for the build" },
        { t: "Camera picture flashes pink while the N95 8GB records", s: "doing", n: "much weaker on the N95 8GB and N82 now, but not gone: a very short dark blink is left; waits for the build" },
        { t: "Build into all ten phones, test each again, put it on GitHub", s: "todo", n: "when the jobs above are done; the phones have to be closed for it" }
      ]
    },
    {
      name: "Graphics chip",
      about: "Asked 22 Dec: emulate the graphics chip, unless it is too hard. Done 22 Dec for the two phones that have one, the N95 8GB and N82 (PowerVR MBX): their 3D is now drawn by the emulator on the PC instead of by the phone's slow processor. The Multimedia menu went from about 3.5 to 17 pictures a second; Maps' globe draws too. No such chip was found in the software of the other eight phones.",
      tasks: [
        { t: "Draw on the PC's graphics card itself", s: "blocked", n: "the chip draws on the PC's processor: WSL's driver for the graphics card does not start for drawing without a window. It would not be faster anyway in the menu: the phone's own processor is the limit there" }
      ]
    },
    {
      name: "Easier multiplayer",
      about: "Asked 22 Dec: connecting should be easier - lobbies that just show up, you only make a password, and you can get in from anywhere. Done 22 Dec: create a lobby with just a name and a password, the list of lobbies found on the network, the invite code (twelve characters), joining by clicking. A review found 13 faults; all fixed. 118 tests pass.",
      tasks: [
        { t: "Lobbies on the same network show up by themselves", s: "todo", n: "built and checked on this PC alone. Not yet seen between two real PCs: needs you and a second PC, and Windows Firewall has to let Java through on the hosting one" },
        { t: "Invite code from anywhere on the internet", s: "blocked", n: "the code works when the host's router opens the port (tick the box; needs UPnP in the router) or the port is forwarded. Without that nothing reaches a home PC: it would need a server of ours on the internet, which this project does not have" }
      ]
    },
    {
      name: "Nokia N79",
      about: "Asked 22 Dec with a picture. Type RM-348, firmware 30.019 (S60 3rd Edition FP2). Boots to the home screen on a test engine; an incoming call rings, is answered and ended. Done 22 Dec: the phone window from your picture with pressable keys, in the phone list, checked twice. Calls, texts, battery, SIM, both cameras, video recording, GPS, WLAN, Bluetooth, radio, Java and Symbian apps and typing work, each checked twice. Since then: a call while it is still starting waits and then rings, the screen turns with the phone, the operator name shows, its own clips and clips with sound play on it, README and setup script are in.",
      tasks: [

      ]
    },
    {
      name: "Nokia N86 8MP",
      about: "Asked 22 Dec with a picture. Type RM-484, firmware 20.115 (S60 3rd Edition FP2, slider with number keys below and media keys above). Done 22 Dec: the phone window from your picture with pressable keys, in the phone list, checked twice. Both slides, calls, texts, battery, SIM, 8 megapixel photos, video recording, music player with its keys, GPS, WLAN, Bluetooth, radio, Java apps and typing work, each checked twice. Since then: early calls wait and ring, the operator name shows, its clips play on it, README and setup script are in.",
      tasks: [
        { t: "Video picture when the phone is turned during playing", s: "doing", n: "fix written, being checked: see the first card" }
      ]
    },
    {
      name: "Play together: lobbies and voice calls",
      about: "Asked 21 Dec: multiplayer with different lobbies, hosted by one player and reached from far away, with real-time voice calling. Finished and taken off the board: 8 items. The video call that the emulator drew over the phone's screen was taken out on 22 Dec (your word: only if it is 100% in the phone's own system).",
      tasks: [
        { t: "Two real PCs over the internet; windows operated by hand", s: "todo", n: "not checked: needs a second PC and a person at each" },
        { t: "The phone software's own video call", s: "blocked", n: "needs a 3G video line from the modem and the video chip; the engine has neither, so no video calling" }
      ]
    },
    {
      name: "More phones at once, webcam and microphone",
      about: "Asked 21 Dec: run several phones (also the same model more than once), give each its own number, call and text between them; the PC's webcam as the phone's live camera; the PC's microphone as the phone's. Finished and taken off the board: 5 items.",
      tasks: [
        { t: "PC microphone as the phone's microphone", s: "doing", n: "being tried since today: see the first card. Until then the microphone can only be recorded during a call (Controls - Calls)" }
      ]
    },
    {
      name: "Nokia 6210 Navigator",
      about: "Asked 21 Dec with a picture. Type RM-367, firmware 05.501 (S60 3rd Edition FP2, 240x320, slide, GPS). In the phone list since 21 Dec; calls, texts, GPS, Bluetooth, radio and camera work. Finished and taken off the board: 14 items. Its own clips and clips with sound play since 22 Dec; when turned, the arrow keys follow the picture.",
      tasks: [
        { t: "Maps past the service terms", s: "todo", n: "Maps opens and stops at Nokia's terms: accept them yourself once, then the map and position can be looked at" },
        { t: "Compass heading on the screen", s: "todo", n: "the compass chip has a driver now and Maps switches it on; no heading seen yet, it is behind the terms" }
      ]
    },
    {
      name: "Nokia E61",
      about: "Asked 21 Dec with a picture. Firmware RM-89 3.0633.09.04 (S60 3rd Edition, 320x240 screen, full keyboard). In the phone list since 21 Dec; calls, texts, battery and typing work. Finished and taken off the board: 14 items. Bluetooth, WLAN and starting installed apps since 22 Dec. The hang on a call after a Bluetooth file is fixed, and the operator name shows. An AMR sound file hangs its player: being fixed, see the first card.",
      tasks: [

      ]
    },
    {
      name: "Nokia 6124 classic",
      about: "Asked 21 Dec with a picture. Its own firmware (RM-422) is not in the Nokia folder; its twin, the 6121 classic (RM-308 v05.11, S60 3rd Edition FP1, 240x320), is, so the phone runs that software. Goal: the same features as the other phones. Finished and taken off the board: 12 items.",
      tasks: [
        { t: "The phone window tried by hand", s: "todo", n: "needs you; sound and Symbian app install were checked 22 Dec" }
      ]
    },
    {
      name: "Nokia N95 8GB",
      about: "The first phone. Real firmware 35.0.001 (Symbian 9.2) in a photo skin. Finished and taken off the board: 26 items.",
      tasks: [
        { t: "SIM removal without any restart", s: "blocked", n: "not possible on the real phone either (SIM under the battery); would need the firmware's own SIM-change notice decoded" },
        { t: "Proximity sensor", s: "blocked", n: "the real N95 8GB has none, so there is nothing to add" },
        { t: "FM radio sound", s: "doing", n: "the tuner works but is silent; see the first card" },
        { t: "Clips with a sound track", s: "doing", n: "finished and checked, waits for the build: see the first card" },
        { t: "Home screen lost when the PC is very busy at the start", s: "doing", n: "fix written, two doubts being settled: see the first card" }
      ]
    },
    {
      name: "Nokia 5800 XpressMusic",
      about: "Touch-screen phone, firmware 31.0.101 (Symbian 9.4, S60 5th Edition). Finished and taken off the board: 26 items.",
      tasks: [
        { t: "Message-centre number set from the start", s: "doing", n: "decoded, works on a test engine: see the first card" },
        { t: "Sound in video clips", s: "doing", n: "clips record without sound; see the first card" },
        { t: "Maps past the service terms", s: "todo", n: "Maps opens; its terms are yours to accept. Outgoing calls, battery, video and typing checked 22 Dec" },
        { t: "Large clips with sound play too slowly", s: "doing", n: "at normal speed on the test build, being checked: see the first card" }
      ]
    },
    {
      name: "Nokia N73",
      about: "Third phone, built by a separate session, with the photo you sent as its skin. Finished and taken off the board: 10 items. Camera with its lens cover, Bluetooth, FM tuning, sending texts and signal bars since 22 Dec. The operator name shows.",
      tasks: [
        { t: "Video clips", s: "blocked", n: "this firmware has no software encoder: it hands the job to a chip the engine does not have" }
      ]
    },
    {
      name: "Nokia E71",
      about: "Fourth phone (asked for 20 Dec, night): keyboard phone, firmware RM-346 (Symbian 9.2, S60 3rd Edition FP1), with the photo you sent as its skin. Finished and taken off the board: 17 items. WPA2, Symbian app install, the clock and the operator name checked 22 Dec.",
      tasks: [
        { t: "Front camera", s: "blocked", n: "the phone has one only for video calls: its Camera app offers no switch to it. Sound was checked and fixed 22 Dec" }
      ]
    },
    {
      name: "Typing with the PC keyboard",
      about: "When a text box is open on the phone, letters typed on the PC go into it. Finished and taken off the board: 4 items. Checked in the app windows 22 Dec: a text typed into a message on the E71 and N86. Nothing left open.",
      tasks: [

      ]
    },
    {
      name: "Phones talk to each other",
      about: "Two phones running at the same time call and text one another. Finished and taken off the board: 9 items. E71 with N73 and N82 with 6124 checked both ways 22 Dec. A call or text to a phone that is still starting waits for it.",
      tasks: [
        { t: "Try it through the app windows themselves", s: "todo", n: "the checks ran on test engines with the same exchange code, not by clicking in the phone windows" },
        { t: "SIM supplies the message centre number", s: "doing", n: "works on nine phones on a test engine: see the first card" },
        { t: "Voice between the phones", s: "blocked", n: "call audio goes through the phones' signal-processor chip, which is not emulated" }
      ]
    },
    {
      name: "Nokia N82",
      about: "Asked 21 Dec: add the N82 from the firmware in the Nokia folder, with the product photo as its skin. Finished and taken off the board: 15 items. Calls and texts both ways, WLAN browsing, pairing, radio, typing, signal bars, video recording and Maps start since 22 Dec. Files go both ways and sound works (checked 22 Dec).",
      tasks: [
        { t: "Keys lock by themselves after a while", s: "todo", n: "the phone's own autolock setting is on by default; unlock with left selection key then *. Could be switched off for new phones" },
        { t: "Message-centre number set from the start", s: "doing", n: "decoded, works on a test engine: see the first card" },
        { t: "Clips with a sound track", s: "doing", n: "finished and checked, waits for the build: see the first card" }
      ]
    }
  ]
};
