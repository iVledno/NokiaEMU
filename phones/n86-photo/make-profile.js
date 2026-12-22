// Writes phone.json for the N86 8MP photo skin. Run with: node phones/n86-photo/make-profile.js
//
// Key areas are measured on the finished art (art/open.png, see MakeSkinN86.java: one art unit is one phone pixel, and the
// picture is made upright there first). round: corner radius; turn: a key that lies askew, in degrees; reach: how far
// outside a thin key the mouse still finds it.
// The key codes are those of the engine's key map for this phone (models/nokia-n86-rm484/keymap.toml), read from its
// firmware. It has two slide switches: f21 out / f22 in for the number keys, f13 out / f14 in for the media keys.
const fs = require('fs');
const path = require('path');

const key = (name, label, qcode, area, pc, more) => {
  const [x, y, w, h, round] = area || [];
  return Object.assign({ name, label, qcode }, area ? { x, y, w, h, round } : {}, more || {}, { pc });
};

const keys = [
  key('lsk', 'Left softkey', 'f5', [55.5, 454, 41, 13.5, 6.7], ['F5', 'OPEN_BRACKET'], { reach: 8 }),
  key('rsk', 'Right softkey', 'f7', [227, 454, 40, 13.5, 6.7], ['F7', 'CLOSE_BRACKET'], { reach: 8 }),
  key('call', 'Call', 'f2', [39.5, 495, 11.2, 42, 5.6], ['F2'], { reach: 8 }),
  key('end', 'End', 'f3', [272.6, 495.5, 11.2, 42, 5.6], ['F3', 'END'], { reach: 8 }),
  key('menu', 'Menu', 'f8', [49.7, 550.3, 52, 24.5, 12.2], ['F8', 'HOME'], { turn: -42.5, reach: 2 }),
  key('clear', 'Clear', 'backspace', [228.5, 568, 37.5, 12, 6], ['BACK_SPACE', 'DELETE'], { reach: 24 }),
  key('up', 'Up', 'up', [142, 474.5, 41, 13, 4], ['UP'], { reach: 8 }),
  key('down', 'Down', 'down', [142, 552.5, 41, 13, 4], ['DOWN'], { reach: 8 }),
  key('left', 'Left', 'left', [116, 499.5, 14, 41, 4], ['LEFT'], { reach: 8 }),
  key('right', 'Right', 'right', [194.5, 499.5, 14, 41, 4], ['RIGHT'], { reach: 8 }),
  key('ok', 'Select', 'f6', [130.5, 488.5, 63.5, 63, 13], ['ENTER', 'F6']),
];
// the number keys: only with the phone slid open
const pad = (c, r) => [[60.7, 128.9, 197.6][c], [634, 670.4, 706.6, 742.7][r] + (c === 2 ? 0.8 : 0), 64.4, 31, 15.5];
const open = { reach: 2, states: ['keypad'] };
'123456789'.split('').forEach((d, i) => keys.push(key(d, d, d, pad(i % 3, Math.floor(i / 3)), [d, 'NUMPAD' + d], open)));
keys.push(
  key('star', '*', 'f9', pad(0, 3), ['F9', 'MULTIPLY'], open),
  key('0', '0', '0', pad(1, 3), ['0', 'NUMPAD0'], open),
  key('hash', '#', 'f10', pad(2, 3), ['F10', 'BACK_SLASH'], open),
  key('power', 'Power', 'f4', null, ['F4']),
  key('volup', 'Volume up', 'f11', null, ['F11', 'ADD']),
  key('voldown', 'Volume down', 'f12', null, ['F12', 'SUBTRACT']),
  key('camera', 'Camera', 'f16', null, ['C'], { half: 'f15' }),   // two-stage: f15 (focus) goes down first
  key('play', 'Play / pause', 'audioplay', null, ['P']),
  key('stop', 'Stop', 'audiostop', null, ['O']),
  key('prev', 'Previous track', 'audioprev', null, ['PAGE_UP']),
  key('next', 'Next track', 'audionext', null, ['PAGE_DOWN']),
);

const closed = { x: 0, y: 0, w: 320, h: 625 };
const profile = {
  id: 'n86',
  name: 'Nokia N86 8MP',
  skin: 'Photo',
  about: '2009 · Symbian S60 3rd Edition FP2 · 8 megapixels',
  // display 25: 5 and 15 to 23 belong to test engines, and the ones below 10 have copies ten further on
  engine: { device: 'nokia-n86-rm484', wslDistro: 'Ubuntu', vncDisplay: 25, qmpPort: 4465 },
  art: { width: 320, height: 806 },
  screen: { x: 42, y: 89, w: 240, h: 320 },
  features: ['sms', 'camera', 'gps', 'wlan', 'bluetooth', 'radio', 'install', 'typing', 'signal'],
  states: [
    { name: 'closed', label: 'Slide closed', image: 'art/closed.png', view: closed, accel: '0,1000,0' },
    { name: 'keypad', label: 'Keypad open', image: 'art/open.png', enterKey: 'f21', leaveKey: 'f22', accel: '0,1000,0' },
    // the music keys behind the upper edge are not on the picture: the closed phone, turned to the left (its top is
    // at the right of the upright screen, engine model top_right = 1)
    { name: 'landscape', label: 'Landscape (media slide)', image: 'art/closed.png', view: closed, rotation: 270, enterKey: 'f13', leaveKey: 'f14', accel: '1000,0,0' },
    { name: 'turned', label: 'Turned on its side (Camera)', image: 'art/closed.png', view: closed, rotation: 270, accel: '1000,0,0' },
  ],
  switches: [{ name: 'cover', label: 'Lens cover open (starts Camera)', on: 'f23', off: 'f24', opensWith: 'camera' }],
  keys,
};
const line = o => JSON.stringify(o).replace(/":/g, '": ').replace(/,"/g, ', "').replace(/^\{/, '{ ').replace(/\}$/, ' }')
  .replace(/\[("[^\]]*)\]/g, m => m.replace(/","/g, '", "'));
const out = ['{',
  ` "id": ${JSON.stringify(profile.id)},`, ` "name": ${JSON.stringify(profile.name)},`, ` "skin": ${JSON.stringify(profile.skin)},`,
  ` "about": ${JSON.stringify(profile.about)},`, ` "engine": ${line(profile.engine)},`, ` "art": ${line(profile.art)},`,
  ` "screen": ${line(profile.screen)},`, ` "features": ${JSON.stringify(profile.features)},`,
  ` "states": [`, profile.states.map(s => '  ' + line(s)).join(',\n'), ` ],`, ` "switches": [`, profile.switches.map(s => '  ' + line(s)).join(',\n'), ` ],`,
  ` "keys": [`, keys.map(k => '  ' + line(k)).join(',\n'), ` ]`, '}', ''].join('\n');
JSON.parse(out);
fs.writeFileSync(path.join(__dirname, 'phone.json'), out);
console.log('wrote phone.json with ' + keys.length + ' keys');
