// The work board's content (board.html reads this file every few seconds). s: done | doing | todo | blocked
window.BOARD = {
  updated: "22 Dec 2026, 01:00",
  now: "Night run (22 Dec): easier multiplayer, the video call inside the phone's screen and both new phone windows are in. Running side by side on test engines: N79 features, N86 8MP features, open items of the 6210 and E61, open items of the N73 with a re-check of the older phones. Each result is checked a second time before it comes off this board.",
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
      about: "Asked 22 Dec with a picture. Type RM-348, firmware 30.019 (S60 3rd Edition FP2). Boots to the home screen on a test engine; an incoming call rings, is answered and ended. Done 22 Dec: the phone window from your picture with pressable keys, in the phone list, checked twice.",
      tasks: [
        { t: "Texts, battery, SIM, outgoing calls", s: "doing", n: "being checked on a test engine" },
        { t: "Camera, GPS, WLAN, Bluetooth, radio, install apps, typing", s: "doing", n: "the pieces are in the phone image; each is being checked" },
        { t: "Setup script, README, phone list", s: "doing" }
      ]
    },
    {
      name: "Nokia N86 8MP",
      about: "Asked 22 Dec with a picture. Type RM-484, firmware 20.115 (S60 3rd Edition FP2, slider with number keys below and media keys above). Done 22 Dec: the phone window from your picture with pressable keys, in the phone list, checked twice.",
      tasks: [
        { t: "Boots to the home screen", s: "doing", n: "a first image reached the first-start questions; the full image is being built" },
        { t: "Slide open, closed and media position", s: "doing", n: "both slides' codes were read from the firmware and the window sends them; being checked on a running phone" },
        { t: "Calls, texts, battery, SIM", s: "todo" },
        { t: "Camera, GPS, WLAN, Bluetooth, radio, install apps, typing", s: "todo" },
        { t: "Setup script, README, phone list", s: "doing" }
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
      about: "Asked 21 Dec with a picture. Type RM-367, firmware 05.501 (S60 3rd Edition FP2, 240x320, slide, GPS). In the phone list since 21 Dec; calls, texts, GPS, Bluetooth, radio and camera work. Finished and taken off the board: 14 items.",
      tasks: [
        { t: "Maps, compass, sound, video clips", s: "todo", n: "not tried yet" }
      ]
    },
    {
      name: "Nokia E61",
      about: "Asked 21 Dec with a picture. Firmware RM-89 3.0633.09.04 (S60 3rd Edition, 320x240 screen, full keyboard). In the phone list since 21 Dec; calls, texts, battery and typing work. Finished and taken off the board: 14 items.",
      tasks: [
        { t: "Bluetooth", s: "blocked", n: "tried 21 Dec with the E71's chip-driver stand-in: the E61's older Bluetooth software starts talking to it, then stops (panic E32USER-CBase 45 after the second vendor command). Taken out again so the phone stays stable; needs its own handling" },
        { t: "WLAN", s: "todo", n: "not tried yet" }
      ]
    },
    {
      name: "Nokia 6124 classic",
      about: "Asked 21 Dec with a picture. Its own firmware (RM-422) is not in the Nokia folder; its twin, the 6121 classic (RM-308 v05.11, S60 3rd Edition FP1, 240x320), is, so the phone runs that software. Goal: the same features as the other phones. Finished and taken off the board: 12 items.",
      tasks: [
        { t: "Sound; sending texts; Symbian app install; the phone window tried by hand", s: "todo", n: "not checked yet" }
      ]
    },
    {
      name: "Nokia N95 8GB",
      about: "The first phone. Real firmware 35.0.001 (Symbian 9.2) in a photo skin. Finished and taken off the board: 26 items.",
      tasks: [
        { t: "SIM removal without any restart", s: "blocked", n: "not possible on the real phone either (SIM under the battery); would need the firmware's own SIM-change notice decoded" },
        { t: "Proximity sensor", s: "blocked", n: "the real N95 8GB has none, so there is nothing to add" },
        { t: "FM radio sound", s: "todo", n: "the tuner works on N95, 5800, E71, N82 but is silent" }
      ]
    },
    {
      name: "Nokia 5800 XpressMusic",
      about: "Touch-screen phone, firmware 31.0.101 (Symbian 9.4, S60 5th Edition). Finished and taken off the board: 26 items.",
      tasks: [
        { t: "Maps opens and shows the position", s: "todo", n: "needs the software OpenGL ES built for this phone" },
        { t: "Check the basics not yet verified", s: "todo", n: "battery control, sounds, outgoing call, files exchange, TV-out window" },
        { t: "Message-centre number set from the start", s: "blocked", n: "researched 21 Dec: the phone reads the centre from the SIM in two steps (count, then records); the record layout is not decoded yet. Until then enter it once in Messaging - Settings - Text message, as with a blank SIM" },
        { t: "Sound in video clips", s: "todo", n: "clips record without sound" }
      ]
    },
    {
      name: "Nokia N73",
      about: "Third phone, built by a separate session, with the photo you sent as its skin. Finished and taken off the board: 10 items.",
      tasks: [
        { t: "Camera: viewfinder and photo", s: "todo", n: "the phone says 'Hardware failure'; needs the camera stand-in adapted to this older firmware" },
        { t: "Bluetooth: on, pair, files both ways", s: "todo", n: "needed to get apps onto the phone" },
        { t: "Operator name and signal bars", s: "todo" },
        { t: "FM radio", s: "todo" },
        { t: "Camera", s: "todo", n: "answers 'Hardware failure': no stand-in camera for this older phone yet" }
      ]
    },
    {
      name: "Nokia E71",
      about: "Fourth phone (asked for 20 Dec, night): keyboard phone, firmware RM-346 (Symbian 9.2, S60 3rd Edition FP1), with the photo you sent as its skin. Finished and taken off the board: 17 items.",
      tasks: [
        { t: "WLAN: join the WPA2 network", s: "todo", n: "the open network is verified; the one with a key was only listed" },
        { t: "Camera: video clip and front camera", s: "todo" },
        { t: "Maps: open and jump to the GPS position", s: "todo" },
        { t: "Clock from the PC, sound, file exchange checked on this phone", s: "todo" },
        { t: "Calls and texts with another running phone", s: "todo" }
      ]
    },
    {
      name: "Typing with the PC keyboard",
      about: "When a text box is open on the phone, letters typed on the PC go into it. Finished and taken off the board: 4 items.",
      tasks: [
        { t: "N73: the same", s: "doing", n: "handed to the N73 session with the method; it adds it once its phone reaches a text box" },
        { t: "Check in the app window: Messaging, Contacts, browser address box", s: "todo", n: "so far the keys were sent to test phones directly; typing in the app window itself is not tried yet" }
      ]
    },
    {
      name: "Phones talk to each other",
      about: "Two phones running at the same time call and text one another. Finished and taken off the board: 9 items.",
      tasks: [
        { t: "Try it through the app windows themselves", s: "todo", n: "the checks ran on test engines with the same exchange code, not by clicking in the phone windows" },
        { t: "E71 and N73 in calls and texts with the others", s: "todo" },
        { t: "SIM supplies the message centre number", s: "todo", n: "today each phone asks for it once before its first text; any number works" },
        { t: "Voice between the phones", s: "blocked", n: "call audio goes through the phones' signal-processor chip, which is not emulated" },
        { t: "Calls and texts checked with the E71, N73 and N82", s: "todo", n: "so far only N95 8GB and 5800, both directions" }
      ]
    },
    {
      name: "Nokia N82",
      about: "Asked 21 Dec: add the N82 from the firmware in the Nokia folder, with the product photo as its skin. Finished and taken off the board: 15 items.",
      tasks: [
        { t: "Typing with the PC keyboard", s: "todo", n: "uses the N95 key map; not tried on this phone" },
        { t: "SIM card and operator name", s: "doing", n: "SIM in works (3G shown); the network name does not show on the home screen" },
        { t: "Calls in and out", s: "doing", n: "incoming call rings, answers and ends; dialling out not tried" },
        { t: "Text messages in and out", s: "doing", n: "incoming message arrives and opens; sending not tried" },
        { t: "WLAN: search, connect, browse", s: "doing", n: "WLAN wizard lists both test networks; connecting not tried" },
        { t: "Bluetooth: on, pair with My PC, files both ways", s: "doing", n: "switches on and receives a file from the PC; pairing and sending from the phone not tried" },
        { t: "FM radio: tune and save stations (no sound)", s: "doing", n: "Visual Radio opens with the tuner; scan and saving not tried on this phone" },
        { t: "Screen rotation", s: "doing", n: "the Camera turns the screen and the phone picture can be turned with it (right-click - Turned on its side); turning by the motion sensor not tried" },
        { t: "Files exchange, clock, battery, sound", s: "todo" },
        { t: "Phone profile in the app, README section with only what was verified", s: "doing", n: "profile and README section written; the app window was not opened with this phone yet" },
        { t: "Keys lock by themselves after a while", s: "todo", n: "the phone's own autolock setting is on by default; unlock with left selection key then *. Could be switched off for new phones" },
        { t: "Message-centre number set from the start", s: "blocked", n: "same as the 5800: needs the SIM record layout; enter it once in Messaging settings" },
        { t: "Operator name on the home screen", s: "blocked", n: "checked 21 Dec: the N95 8GB does not show it either, so it is not an N82 fault; cause not found" }
      ]
    }
  ]
};
