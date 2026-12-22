// Writes phone.json for the N79 photo skin. Run with: node phones/n79-photo/make-profile.js
//
// Key areas are measured on the finished art (art/phone.png, see MakeSkinN79.java: one art unit is one phone pixel, and
// the picture is made upright there first). The key codes are the ones the engine's key map for this phone
// (models/nokia-n79-rm348/keymap.toml) gives the PC keys; the PC keys are the N95's. The long silver key at the
// left edge is the Multimedia key. The volume, camera and power keys are not on the picture: keyboard only.
// round: corner radius; reach: how far outside a thin key the mouse still finds it.
const fs = require('fs');
const path = require('path');

const key = (name, label, qcode, area, pc, more) => {
  const [x, y, w, h, round] = area || [];
  return Object.assign({ name, label, qcode }, area ? { x, y, w, h, round } : {}, more || {}, { pc });
};

const keys = [
  key('lsk', 'Left softkey', 'f5', [54, 461.5, 42, 14, 7], ['F5', 'OPEN_BRACKET'], { reach: 8 }),
  key('rsk', 'Right softkey', 'f7', [232.5, 461.5, 41.5, 14, 7], ['F7', 'CLOSE_BRACKET'], { reach: 8 }),
  key('menu', 'Menu', 'f8', [60.5, 487, 30, 26, 8], ['F8', 'HOME'], { reach: 4 }),
  key('clear', 'Clear', 'backspace', [238, 487, 30, 26, 8], ['BACK_SPACE', 'DELETE'], { reach: 4 }),
  key('call', 'Call', 'f2', [54, 524, 42, 14, 7], ['F2'], { reach: 6 }),
  key('end', 'End', 'f3', [232.5, 524, 41.5, 14, 7], ['F3', 'END'], { reach: 6 }),
  key('multimedia', 'Multimedia', 'f20', [24.3, 471.5, 17, 56.5, 8.5], ['M'], { reach: 3 }),
  key('up', 'Up', 'up', [145.5, 448.5, 37.5, 31, 9], ['UP'], { reach: 4 }),
  key('down', 'Down', 'down', [145.5, 519.5, 37.5, 31, 9], ['DOWN'], { reach: 4 }),
  key('left', 'Left', 'left', [113.5, 481, 30.5, 37, 9], ['LEFT'], { reach: 4 }),
  key('right', 'Right', 'right', [184.5, 481, 30.5, 37, 9], ['RIGHT'], { reach: 4 }),
  key('ok', 'Select', 'f6', [145.5, 481, 37.5, 37, 10], ['ENTER', 'F6']),
];
// the number keys are strips that sag towards the middle and are cut round at the phone's lower corners
const pad = {
  1: [24, 550.5, 94.5, 34, 3], 2: [120.5, 556.5, 86, 29, 3], 3: [208.5, 550.5, 94, 34, 3],
  4: [24, 588, 94.5, 33.5, 3], 5: [120.5, 589, 86, 34, 3], 6: [208.5, 588, 94, 33.5, 3],
  7: [24, 625, 94.5, 33, 3], 8: [120.5, 626.5, 86, 34.5, 3], 9: [208.5, 625, 94, 33, 3],
  star: [32, 663.5, 86.5, 27, 12], 0: [120.5, 665, 86, 32, 3], hash: [208.5, 663.5, 86.5, 27, 12],
};
'123456789'.split('').forEach(d => keys.push(key(d, d, d, pad[d], [d, 'NUMPAD' + d])));
keys.push(
  key('star', '*', 'f9', pad.star, ['F9', 'MULTIPLY']),
  key('0', '0', '0', pad[0], ['0', 'NUMPAD0']),
  key('hash', '#', 'f10', pad.hash, ['F10', 'BACK_SLASH']),
  key('power', 'Power', 'f4', null, ['F4']),
  key('volup', 'Volume up', 'f11', null, ['F11', 'ADD']),
  key('voldown', 'Volume down', 'f12', null, ['F12', 'SUBTRACT']),
  key('camera', 'Camera', 'f16', null, ['C'], { half: 'f15' }),   // two-stage: f15 (focus) goes down first
);

const profile = {
  id: 'n79',
  name: 'Nokia N79',
  skin: 'Photo',
  about: '2008 · Symbian S60 3rd Edition FP2',
  engine: { device: 'nokia-n79-rm348', wslDistro: 'Ubuntu', vncDisplay: 10, qmpPort: 4450 },
  art: { width: 330, height: 724 },
  screen: { x: 43, y: 78, w: 240, h: 320 },
  features: ['sms', 'camera', 'gps', 'wlan', 'bluetooth', 'radio', 'install', 'typing', 'signal'],
  unlock: 'star',   // the key after the left soft key that opens the key lock
  states: [
    { name: 'upright', label: 'Held upright', image: 'art/phone.png', accel: '0,1000,0' },
    // held with its right side up; the Camera and the turned screen have their picture's top there
    // (engine model top_right = 1)
    { name: 'landscape', label: 'Turned on its side', image: 'art/phone.png', rotation: 270, accel: '1000,0,0' },
  ],
  switches: [{ name: 'cover', label: 'Lens cover open (starts Camera)', on: 'f23', off: 'f24', opensWith: 'camera' }],
  keys,
};
const line = o => JSON.stringify(o).replace(/":/g, '": ').replace(/,"/g, ', "').replace(/^\{/, '{ ').replace(/\}$/, ' }')
  .replace(/\[("[^\]]*)\]/g, m => m.replace(/","/g, '", "'));
const out = ['{',
  ` "id": ${JSON.stringify(profile.id)},`, ` "name": ${JSON.stringify(profile.name)},`, ` "skin": ${JSON.stringify(profile.skin)},`,
  ` "about": ${JSON.stringify(profile.about)},`, ` "engine": ${line(profile.engine)},`, ` "art": ${line(profile.art)},`,
  ` "screen": ${line(profile.screen)},`, ` "features": ${JSON.stringify(profile.features)},`, ` "unlock": ${JSON.stringify(profile.unlock)},`,
  ` "states": [`, profile.states.map(s => '  ' + line(s)).join(',\n'), ` ],`, ` "switches": [`, profile.switches.map(s => '  ' + line(s)).join(',\n'), ` ],`,
  ` "keys": [`, keys.map(k => '  ' + line(k)).join(',\n'), ` ]`, '}', ''].join('\n');
JSON.parse(out);
fs.writeFileSync(path.join(__dirname, 'phone.json'), out);
console.log('wrote phone.json with ' + keys.length + ' keys');
