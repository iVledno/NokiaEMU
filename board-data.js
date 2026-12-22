// The work board's content (board.html reads this file every few seconds). s: done | doing | todo | blocked
window.BOARD = {
  updated: "22 Dec 2026, 10:22",
  now: "22 Dec, morning: calls and texts to a phone that is still starting now wait for it, the operator name shows on all ten phones, and phones play their own clips. Being fixed: clips with sound on the N95 8GB and N82, the video picture when a phone is turned, a home screen lost on a busy PC. Drive C: ran full at 9:00 and stopped all test phones; repaired, nothing of yours was lost, but C: has only about 1 GB free.",
  projects: [
    {
      name: "Easier multiplayer",
      about: "Asked 22 Dec: connecting should be easier - lobbies that just show up, you only make a password, and you can get in from anywhere. Done 22 Dec: create a lobby with just a name and a password, the list of lobbies found on the network, the invite code (twelve characters), joining by clicking. A review found 13 faults in it and in the video call; all fixed. 119 tests pass.",
      tasks: [
        { t: "Lobbies on the same network show up by themselves", s: "doing", n: "built and checked on this PC alone (the lobby answers whoever looks). Not yet seen between two real PCs: Windows Firewall has to let Java through on the hosting PC" },
        { t: "Invite code from anywhere on the internet", s: "blocked", n: "the code works when the host's router opens the port (tick the box; needs UPnP in the router) or the port is forwarded. Without that nothing reaches a home PC: it would need a server of ours on the internet, which this project does not have" }
      ]
    },
    {
      name: "Video call inside the phone",
      about: "Asked 22 Dec: the video call should be in the phone itself, not in a separate window. Done 22 Dec: the other side's picture is drawn in the middle of the phone's own screen (own picture small in the corner), camera on Ctrl+K, microphone on Ctrl+M, both also in the phone's right-click menu. The separate call window is gone. The picture stays upright on a turned phone.",
      tasks: [
        { t: "The phone software's own 3G video call", s: "blocked", n: "the firmware's Video call option needs a 3G video bearer from the modem and the video chip, neither of which the engine has. What works instead: the emulator draws the other side's webcam on the phone's own screen during a normal call" },
        { t: "Check on the real webcam with a phone window open", s: "todo", n: "tested with a moving test picture only: your webcam is not switched on by the checks. Ctrl+K in the phone window during an answered call" }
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
        { t: "Video picture when the phone is turned during playing", s: "doing", n: "its own clips play since 22 Dec; turning the phone in the middle of one leaves stripes round the picture until the player is closed. Being fixed" }
      ]
    },
    {
      name: "Play together: lobbies, voice and video calls",
      about: "Asked 21 Dec: multiplayer with different lobbies, hosted by one player and reached from far away, with real-time voice calling and video calling. Finished and taken off the board: 8 items.",
      tasks: [
        { t: "Two real PCs over the internet; windows operated by hand", s: "todo", n: "not checked: needs a second PC and a person at each" }
      ]
    },
    {
      name: "More phones at once, webcam and microphone",
      about: "Asked 21 Dec: run several phones (also the same model more than once), give each its own number, call and text between them; the PC's webcam as the phone's live camera; the PC's microphone as the phone's. Finished and taken off the board: 5 items.",
      tasks: [
        { t: "PC microphone as the phone's microphone", s: "blocked", n: "looked at 21 Dec: the phones record sound through their signal-processor chip, which the engine does not have (same reason clips have no sound). The engine's sound part only plays. Today: the microphone can be recorded during a call (Controls - Calls)" }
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
      about: "Asked 21 Dec with a picture. Firmware RM-89 3.0633.09.04 (S60 3rd Edition, 320x240 screen, full keyboard). In the phone list since 21 Dec; calls, texts, battery and typing work. Finished and taken off the board: 14 items. Bluetooth, WLAN and starting installed apps since 22 Dec. The hang on a call after a Bluetooth file is fixed, and the operator name shows. Nothing left open.",
      tasks: [

      ]
    },
    {
      name: "Nokia 6124 classic",
      about: "Asked 21 Dec with a picture. Its own firmware (RM-422) is not in the Nokia folder; its twin, the 6121 classic (RM-308 v05.11, S60 3rd Edition FP1, 240x320), is, so the phone runs that software. Goal: the same features as the other phones. Finished and taken off the board: 12 items.",
      tasks: [
        { t: "Sound; Symbian app install; the phone window tried by hand", s: "todo", n: "sending texts and recording clips were checked 22 Dec" }
      ]
    },
    {
      name: "Nokia N95 8GB",
      about: "The first phone. Real firmware 35.0.001 (Symbian 9.2) in a photo skin. Finished and taken off the board: 26 items.",
      tasks: [
        { t: "SIM removal without any restart", s: "blocked", n: "not possible on the real phone either (SIM under the battery); would need the firmware's own SIM-change notice decoded" },
        { t: "Proximity sensor", s: "blocked", n: "the real N95 8GB has none, so there is nothing to add" },
        { t: "FM radio sound", s: "todo", n: "the tuner works on N95, 5800, E71, N82 but is silent" },
        { t: "Clips with a sound track", s: "doing", n: "its own clips play since 22 Dec; a clip with AAC sound is silent and starts late, one with AMR sound stops the player. Being fixed" },
        { t: "Home screen lost when the PC is very busy at the start", s: "doing", n: "the phone closes its home screen when it does not answer within 10 seconds; the limit is being lengthened, for all phones" }
      ]
    },
    {
      name: "Nokia 5800 XpressMusic",
      about: "Touch-screen phone, firmware 31.0.101 (Symbian 9.4, S60 5th Edition). Finished and taken off the board: 26 items.",
      tasks: [
        { t: "Message-centre number set from the start", s: "blocked", n: "researched 21 Dec: the phone reads the centre from the SIM in two steps (count, then records); the record layout is not decoded yet. Until then enter it once in Messaging - Settings - Text message, as with a blank SIM" },
        { t: "Sound in video clips", s: "todo", n: "clips record without sound" },
        { t: "Maps past the service terms", s: "todo", n: "Maps opens; its terms are yours to accept. Outgoing calls, battery, video and typing checked 22 Dec" },
        { t: "Large clips with sound play too slowly", s: "doing", n: "small ones play in time; a 320x240 H.264 clip runs at about 70 % speed. Being looked at" }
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
        { t: "Front camera; sound", s: "todo", n: "not checked on this phone" }
      ]
    },
    {
      name: "Typing with the PC keyboard",
      about: "When a text box is open on the phone, letters typed on the PC go into it. Finished and taken off the board: 4 items.",
      tasks: [
        { t: "Check in the app window: Messaging, Contacts, browser address box", s: "todo", n: "so far the keys were sent to test phones directly; typing in the app window itself is not tried yet" }
      ]
    },
    {
      name: "Phones talk to each other",
      about: "Two phones running at the same time call and text one another. Finished and taken off the board: 9 items. E71 with N73 and N82 with 6124 checked both ways 22 Dec. A call or text to a phone that is still starting waits for it.",
      tasks: [
        { t: "Try it through the app windows themselves", s: "todo", n: "the checks ran on test engines with the same exchange code, not by clicking in the phone windows" },
        { t: "SIM supplies the message centre number", s: "todo", n: "today each phone asks for it once before its first text; any number works" },
        { t: "Voice between the phones", s: "blocked", n: "call audio goes through the phones' signal-processor chip, which is not emulated" }
      ]
    },
    {
      name: "Nokia N82",
      about: "Asked 21 Dec: add the N82 from the firmware in the Nokia folder, with the product photo as its skin. Finished and taken off the board: 15 items. Calls and texts both ways, WLAN browsing, pairing, radio, typing, signal bars, video recording and Maps start since 22 Dec.",
      tasks: [
        { t: "Keys lock by themselves after a while", s: "todo", n: "the phone's own autolock setting is on by default; unlock with left selection key then *. Could be switched off for new phones" },
        { t: "Message-centre number set from the start", s: "blocked", n: "same as the 5800: needs the SIM record layout; enter it once in Messaging settings" },
        { t: "Clips with a sound track", s: "doing", n: "its own clips play since 22 Dec; clips with sound play silently or stop the player. Being fixed, same as on the N95 8GB" },
        { t: "Files exchange, sound", s: "todo", n: "not checked on this phone" }
      ]
    }
  ]
};
