// Writes phone.json for the N73 photo skin. Run with: node phones/n73-photo/make-profile.js
//
// Key areas are measured on the photograph (source/photo.webp, 1414x2000) and given here in its pixels; one
// art unit is one phone pixel = 2.53 photo pixels, and the picture starts at (315,77) of the photograph
// (prep.py). The key codes are the ones the engine's N73 key map (models/nokia-n73-rm132/keymap.toml) gives
// the PC keys; the PC keys are the N95's.
const fs = require('fs');
const path = require('path');

const S = 2.53, X0 = 315, Y0 = 77;
const r2 = v => Math.round(v * 100) / 100;
// x and y of a key's corners in the photograph
const area = (x1, y1, x2, y2) => ({ x: r2((x1 - X0) / S), y: r2((y1 - Y0) / S), w: r2((x2 - x1) / S), h: r2((y2 - y1) / S) });
const key = (name, label, qcode, a, pc, more) => Object.assign({ name, label, qcode }, a || {}, more || {}, { pc });

const colX = [[472, 645], [648, 817], [821, 993]];          // the three keypad columns
const rowY = [[1465, 1552], [1555, 1639], [1642, 1725], [1728, 1815]];
const pad = (c, r) => area(colX[c][0], rowY[r][0], colX[c][1], rowY[r][1]);

const keys = [
  key('lsk', 'Left softkey', 'f5', area(428, 1285, 615, 1365), ['F5', 'OPEN_BRACKET']),
  key('rsk', 'Right softkey', 'f7', area(848, 1285, 1037, 1365), ['F7', 'CLOSE_BRACKET']),
  key('call', 'Call', 'f2', area(428, 1367, 615, 1454), ['F2']),
  key('end', 'End', 'f3', area(848, 1367, 1037, 1454), ['F3', 'END']),
  key('up', 'Up', 'up', area(633, 1299, 830, 1327), ['UP']),
  key('down', 'Down', 'down', area(633, 1405, 830, 1435), ['DOWN']),
  key('left', 'Left', 'left', area(615, 1327, 680, 1405), ['LEFT']),
  key('right', 'Right', 'right', area(785, 1327, 848, 1405), ['RIGHT']),
  key('ok', 'Select', 'f6', area(680, 1327, 785, 1405), ['ENTER', 'F6']),
  key('menu', 'Menu', 'f8', area(400, 1462, 467, 1632), ['F8', 'HOME']),
  key('edit', 'Edit (pencil)', 'f1', area(400, 1639, 467, 1802), ['F1', 'E']),
  key('multimedia', 'Multimedia', 'f20', area(1000, 1462, 1067, 1632), ['M']),
  key('clear', 'Clear', 'backspace', area(1000, 1639, 1067, 1802), ['BACK_SPACE', 'DELETE']),
];
'123456789'.split('').forEach((d, i) => keys.push(key(d, d, d, pad(i % 3, Math.floor(i / 3)), [d, 'NUMPAD' + d])));
keys.push(
  key('star', '*', 'f9', pad(0, 3), ['F9', 'MULTIPLY']),
  key('0', '0', '0', pad(1, 3), ['0', 'NUMPAD0']),
  key('hash', '#', 'f10', pad(2, 3), ['F10', 'BACK_SLASH']),
  key('power', 'Power', 'f4', null, ['F4']),
  key('volup', 'Volume up', 'f11', null, ['F11', 'ADD']),
  key('voldown', 'Volume down', 'f12', null, ['F12', 'SUBTRACT']),
  key('camera', 'Camera', 'f16', null, ['C'], { half: 'f15' }),
);

const profile = {
  id: 'n73',
  name: 'Nokia N73',
  skin: 'Photo',
  about: '2006 · Symbian S60 3rd Edition',
  engine: { device: 'nokia-n73-rm133', wslDistro: 'Ubuntu', vncDisplay: 6, qmpPort: 4446 },
  art: { width: 334, height: 730 },
  screen: { x: 46, y: 84, w: 240, h: 320 },
  features: ['sms', 'camera', 'bluetooth', 'radio', 'install', 'typing', 'signal'],
  // The N73's camera has a sliding lens cover: opening it (f13) starts Camera with the main camera, which is used
  // lying on its side; closing it (f14) ends Camera. With the cover closed, Camera from the menu uses the front one.
  // The Gallery shows pictures lying on the side too, with the cover closed.
  unlock: 'star',   // the key after the left soft key that opens the key lock
  states: [
    { name: 'upright', label: 'Held upright, lens cover closed', image: 'art/phone.png', enterKey: 'f14' },
    { name: 'camera', label: 'Lens cover open (camera)', image: 'art/phone.png', rotation: 90, enterKey: 'f13' },
    { name: 'landscape', label: 'Turned on its side, lens cover closed', image: 'art/phone.png', rotation: 90, enterKey: 'f14' },
  ],
  keys,
};
const line = o => JSON.stringify(o).replace(/":/g, '": ').replace(/,"/g, ', "').replace(/^\{/, '{ ').replace(/\}$/, ' }')
  .replace(/\[("[^\]]*)\]/g, m => m.replace(/","/g, '", "'));
const out = ['{',
  ` "id": ${JSON.stringify(profile.id)},`, ` "name": ${JSON.stringify(profile.name)},`, ` "skin": ${JSON.stringify(profile.skin)},`,
  ` "about": ${JSON.stringify(profile.about)},`, ` "engine": ${line(profile.engine)},`, ` "art": ${line(profile.art)},`,
  ` "screen": ${line(profile.screen)},`, ` "features": ${JSON.stringify(profile.features)},`, ` "unlock": ${JSON.stringify(profile.unlock)},`,
  ` "states": [`, profile.states.map(s => '  ' + line(s)).join(',\n'), ` ],`,
  ` "keys": [`, keys.map(k => '  ' + line(k)).join(',\n'), ` ]`, '}', ''].join('\n');
JSON.parse(out);
fs.writeFileSync(path.join(__dirname, 'phone.json'), out);
console.log('wrote phone.json with ' + keys.length + ' keys');
