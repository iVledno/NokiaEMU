// Writes phone.json for the 6124 classic photo skin. Run with: node phones/6124c-photo/make-profile.js
//
// Key areas are measured on the finished art at two pixels per art unit and given here in those pixels (so a
// value here is twice the art unit; one art unit is one phone pixel, see prep.py). The key codes are the ones
// the engine's key map for this phone (models/nokia-6121c-rm308/keymap.toml, engine patch 0037) gives the PC keys; the PC
// keys are the N95's.
const fs = require('fs');
const path = require('path');

const r2 = v => Math.round(v * 100) / 100;
const area = (x1, y1, x2, y2) => ({ x: r2(x1 / 2), y: r2(y1 / 2), w: r2((x2 - x1) / 2), h: r2((y2 - y1) / 2) });
const key = (name, label, qcode, a, pc, more) => Object.assign({ name, label, qcode }, a || {}, more || {}, { pc });

const colX = [[60, 262], [262, 460], [460, 690]];          // the three keypad columns
const rowY = [[1195, 1285], [1285, 1375], [1375, 1465], [1465, 1560]];
const pad = (c, r) => area(colX[c][0], rowY[r][0], colX[c][1], rowY[r][1]);

const keys = [
  key('lsk', 'Left softkey', 'f5', area(40, 945, 232, 1022), ['F5', 'OPEN_BRACKET']),
  key('rsk', 'Right softkey', 'f7', area(516, 945, 700, 1022), ['F7', 'CLOSE_BRACKET']),
  key('menu', 'Menu', 'f8', area(30, 1028, 184, 1108), ['F8', 'HOME']),
  key('clear', 'Clear', 'backspace', area(540, 1028, 704, 1108), ['BACK_SPACE', 'DELETE']),
  key('call', 'Call', 'f2', area(60, 1116, 240, 1192), ['F2']),
  key('end', 'End', 'f3', area(506, 1116, 690, 1192), ['F3', 'END']),
  key('up', 'Up', 'up', area(290, 950, 426, 1000), ['UP']),
  key('down', 'Down', 'down', area(290, 1140, 426, 1190), ['DOWN']),
  key('left', 'Left', 'left', area(240, 1000, 290, 1140), ['LEFT']),
  key('right', 'Right', 'right', area(426, 1000, 476, 1140), ['RIGHT']),
  key('ok', 'Select', 'f6', area(290, 1000, 426, 1140), ['ENTER', 'F6']),
];
'123456789'.split('').forEach((d, i) => keys.push(key(d, d, d, pad(i % 3, Math.floor(i / 3)), [d, 'NUMPAD' + d])));
keys.push(
  key('star', '*', 'f9', pad(0, 3), ['F9', 'MULTIPLY']),
  key('0', '0', '0', pad(1, 3), ['0', 'NUMPAD0']),
  key('hash', '#', 'f10', pad(2, 3), ['F10', 'BACK_SLASH']),
  key('power', 'Power', 'f4', null, ['F4']),
  key('volup', 'Volume up', 'f11', null, ['F11', 'ADD']),
  key('voldown', 'Volume down', 'f12', null, ['F12', 'SUBTRACT']),
);

const profile = {
  id: '6124c',
  name: 'Nokia 6124 classic',
  skin: 'Photo',
  about: '2007 · Symbian S60 3rd Edition FP1 · 6121 classic software',
  engine: { device: 'nokia-6121c-rm308', wslDistro: 'Ubuntu', vncDisplay: 2, qmpPort: 4442 },
  art: { width: 374, height: 822 },
  screen: { x: 61, y: 101, w: 240, h: 320 },
  features: ['sms', 'camera', 'bluetooth', 'radio', 'install', 'typing', 'signal'],
  unlock: 'star',   // the key after the left soft key that opens the key lock
  states: [
    { name: 'upright', label: 'Held upright', image: 'art/phone.png' },
    // the Camera turns the picture: its top is then at the left of the upright screen
    { name: 'landscape', label: 'Turned on its side', image: 'art/phone.png', rotation: 90 },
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
