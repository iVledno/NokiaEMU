// The work board's content (board.html reads this file every few seconds). s: done | doing | todo | blocked
window.BOARD = {
  updated: "19 Dec 2026, 22:50",
  now: "Comparing the upscaled N95 photos; the N73 session is unpacking the firmware",
  projects: [
    {
      name: "Nokia N95 8GB",
      about: "The first phone. Real firmware 35.0.001 in a photo skin.",
      tasks: [
        { t: "Boots, keys, slide positions, photo skin", s: "done" },
        { t: "Calls, text messages, sound, battery, SIM", s: "done" },
        { t: "Camera: photo and video, back and front", s: "done", n: "a still picture, clips without sound" },
        { t: "GPS position and Maps", s: "done" },
        { t: "Bluetooth: pairing, files both ways", s: "done" },
        { t: "WLAN", s: "done" },
        { t: "TV-out window, files exchange, screenshots", s: "done" },
        { t: "Better photo for the skin", s: "doing", n: "upscaling the two photos you sent to compare with the current one" },
        { t: "Power key menu (profiles, switch off)", s: "todo", n: "not checked yet on this phone" },
        { t: "Taking the SIM out while the phone is on", s: "todo" },
        { t: "FM radio", s: "todo" },
        { t: "Proximity sensor", s: "blocked", n: "the real N95 8GB has no proximity sensor" }
      ]
    },
    {
      name: "Nokia 5800 XpressMusic",
      about: "Touch-screen phone, firmware 31.0.101. Gets everything the N95 has.",
      tasks: [
        { t: "Boots, touch screen, keys, photo skin", s: "done" },
        { t: "Calls and incoming text messages", s: "done" },
        { t: "Screen turns with the phone", s: "done" },
        { t: "A tap wakes the screen after the light goes off", s: "done" },
        { t: "Covering the proximity sensor", s: "done", n: "Controls – Proximity sensor: in a call the screen goes off and comes back" },
        { t: "Power key menu (profiles, switch off)", s: "todo" },
        { t: "Taking the SIM out while the phone is on", s: "todo" },
        { t: "Camera: photo and video, back and front", s: "todo" },
        { t: "GPS position and Maps", s: "todo" },
        { t: "Bluetooth: pairing, files both ways", s: "todo" },
        { t: "WLAN", s: "todo" },
        { t: "FM radio", s: "todo" }
      ]
    },
    {
      name: "Nokia N73",
      about: "Third phone, built by a separate session, with the photo you sent as its skin.",
      tasks: [
        { t: "N73 firmware", s: "done", n: "you provided RM-133 4.08 and RM-132 3.07" },
        { t: "Photo skin with every key clickable", s: "doing", n: "the separate session is on it" },
        { t: "Build the phone image and boot to the home screen", s: "todo" },
        { t: "Calls, messages, camera and the rest", s: "todo" },
        { t: "README section", s: "todo" }
      ]
    },
    {
      name: "App installer",
      about: "Pick Java (.jar/.jad) or Symbian (.sis/.sisx) apps on the PC and get them onto the phone.",
      tasks: [
        { t: "Design: how a file reaches the phone and gets installed", s: "todo" },
        { t: "Installer window in the app", s: "todo" },
        { t: "Check with a Java app and a Symbian app on each phone", s: "todo" }
      ]
    }
  ]
};
