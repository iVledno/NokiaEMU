// Writes phone.json for the 6210 Navigator photo skin. Run with: node phones/6210n-photo/make-profile.js
//
// Key areas are measured on the picture itself (source/6210.webp, 1537x2000) and given here in its pixels; they
// are turned into art units (one art unit is one phone pixel, see MakeSkin6210N.java for the numbers). The key
// codes are the ones the engine's key map for this phone (models/nokia-6210n-rm367/keymap.toml, engine patch
// 0040) gives the PC keys; the PC keys are the N95's. The End key is also the power key on the real phone; here
// Power is a key of the PC keyboard only (F4). The blue Navigator key (f20) opens Maps; the camera key is on the
// phone's side, out of the picture: C on the PC keyboard.
const fs = require('fs');
const path = require('path');

const S = 2.24, X0 = 505 - 38 * S, Y0 = 294 - 114 * S;
const r2 = v => Math.round(v * 100) / 100;
const area = (x1, y1, x2, y2) => ({ x: r2((x1 - X0) / S), y: r2((y1 - Y0) / S), w: r2((x2 - x1) / S), h: r2((y2 - y1) / S) });
const key = (name, label, qcode, a, pc, more) => Object.assign({ name, label, qcode }, a || {}, more || {}, { pc });

const colX = [[455, 657], [657, 897], [897, 1100]];        // the three keypad columns
const rowY = [[1520, 1622], [1622, 1717], [1717, 1812], [1812, 1908]];
const pad = (c, r) => area(colX[c][0], rowY[r][0], colX[c][1], rowY[r][1]);

const keys = [
  key('lsk', 'Left softkey', 'f5', area(470, 1120, 640, 1215), ['F5', 'OPEN_BRACKET']),
  key('rsk', 'Right softkey', 'f7', area(905, 1120, 1080, 1215), ['F7', 'CLOSE_BRACKET']),
  key('menu', 'Menu', 'f8', area(505, 1222, 628, 1298), ['F8', 'HOME']),
  key('clear', 'Clear', 'backspace', area(922, 1222, 1045, 1298), ['BACK_SPACE', 'DELETE']),
  key('call', 'Call', 'f2', area(470, 1308, 640, 1420), ['F2']),
  key('end', 'End', 'f3', area(905, 1308, 1080, 1420), ['F3', 'END']),
  key('up', 'Up', 'up', area(695, 1138, 850, 1192), ['UP']),
  key('down', 'Down', 'down', area(695, 1332, 850, 1386), ['DOWN']),
  key('left', 'Left', 'left', area(652, 1192, 706, 1332), ['LEFT']),
  key('right', 'Right', 'right', area(840, 1192, 894, 1332), ['RIGHT']),
  key('ok', 'Select', 'f6', area(706, 1192, 840, 1332), ['ENTER', 'F6']),
];
'123456789'.split('').forEach((d, i) => keys.push(key(d, d, d, pad(i % 3, Math.floor(i / 3)), [d, 'NUMPAD' + d])));
keys.push(
  key('star', '*', 'f9', pad(0, 3), ['F9', 'MULTIPLY']),
  key('0', '0', '0', pad(1, 3), ['0', 'NUMPAD0']),
  key('hash', '#', 'f10', pad(2, 3), ['F10', 'BACK_SLASH']),
  key('power', 'Power', 'f4', null, ['F4']),
  key('navigator', 'Navigator (Maps)', 'f20', area(735, 1408, 820, 1488), ['M']),
  key('camera', 'Camera', 'f16', null, ['C'], { half: 'f15' }),   // two-stage: f15 (focus) goes down first
  key('volup', 'Volume up', 'f11', null, ['F11', 'ADD']),
  key('voldown', 'Volume down', 'f12', null, ['F12', 'SUBTRACT']),
);

const profile = {
  id: '6210n',
  name: 'Nokia 6210 Navigator',
  skin: 'Photo',
  about: '2008 · Symbian S60 3rd Edition FP2 · GPS navigator',
  engine: { device: 'nokia-6210n-rm367', wslDistro: 'Ubuntu', vncDisplay: 8, qmpPort: 4448 },
  art: { width: 320, height: 864 },
  screen: { x: 38, y: 114, w: 240, h: 320 },
  features: ['sms', 'camera', 'gps', 'bluetooth', 'radio', 'install', 'typing', 'signal'],
  states: [
    { name: 'upright', label: 'Held upright', image: 'art/phone.png', accel: '0,1000,0' },
    // the Camera turns the picture: its top is then at the right of the upright screen (engine model top_right = 1)
    { name: 'landscape', label: 'Turned on its side', image: 'art/phone.png', rotation: 270, accel: '1000,0,0' },
  ],
  keys,
};
const line = o => JSON.stringify(o).replace(/":/g, '": ').replace(/,"/g, ', "').replace(/^\{/, '{ ').replace(/\}$/, ' }')
  .replace(/\[("[^\]]*)\]/g, m => m.replace(/","/g, '", "'));
const out = ['{',
  ` "id": ${JSON.stringify(profile.id)},`, ` "name": ${JSON.stringify(profile.name)},`, ` "skin": ${JSON.stringify(profile.skin)},`,
  ` "about": ${JSON.stringify(profile.about)},`, ` "engine": ${line(profile.engine)},`, ` "art": ${line(profile.art)},`,
  ` "screen": ${line(profile.screen)},`, ` "features": ${JSON.stringify(profile.features)},`,
  ` "states": [`, profile.states.map(s => '  ' + line(s)).join(',\n'), ` ],`,
  ` "keys": [`, keys.map(k => '  ' + line(k)).join(',\n'), ` ]`, '}', ''].join('\n');
JSON.parse(out);
fs.writeFileSync(path.join(__dirname, 'phone.json'), out);
console.log('wrote phone.json with ' + keys.length + ' keys');
