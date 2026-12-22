// Writes phone.json for the N82 photo skin. Run with: node phones/n82-photo/make-profile.js
//
// Key areas are measured on the finished art at two pixels per art unit and given here in those pixels (so a
// value here is twice the art unit; one art unit is one phone pixel, see prep.py). The key codes are the ones
// the engine's N82 key map (models/nokia-n82-rm313/keymap.toml, engine patch 0032) gives the PC keys; the PC
// keys are the N95's.
const fs = require('fs');
const path = require('path');

const r2 = v => Math.round(v * 100) / 100;
const area = (x1, y1, x2, y2) => ({ x: r2(x1 / 2), y: r2(y1 / 2), w: r2((x2 - x1) / 2), h: r2((y2 - y1) / 2) });
const key = (name, label, qcode, a, pc, more) => Object.assign({ name, label, qcode }, a || {}, more || {}, { pc });

const colX = [[100, 252], [258, 410], [434, 578]];          // the three keypad columns
const rowY = [[1116, 1179], [1180, 1242], [1243, 1305], [1306, 1372]];
const pad = (c, r) => area(colX[c][0], rowY[r][0], colX[c][1], rowY[r][1]);

const keys = [
  key('lsk', 'Left softkey', 'f5', area(100, 938, 242, 1010), ['F5', 'OPEN_BRACKET']),
  key('rsk', 'Right softkey', 'f7', area(436, 938, 576, 990), ['F7', 'CLOSE_BRACKET']),
  key('call', 'Call', 'f2', area(34, 896, 98, 1134), ['F2']),
  key('end', 'End', 'f3', area(578, 896, 642, 1134), ['F3', 'END']),
  key('up', 'Up', 'up', area(282, 926, 392, 958), ['UP']),
  key('down', 'Down', 'down', area(282, 1068, 392, 1102), ['DOWN']),
  key('left', 'Left', 'left', area(244, 958, 282, 1068), ['LEFT']),
  key('right', 'Right', 'right', area(392, 958, 434, 1068), ['RIGHT']),
  key('ok', 'Select', 'f6', area(282, 958, 392, 1068), ['ENTER', 'F6']),
  key('menu', 'Menu', 'f8', area(100, 1012, 242, 1090), ['F8', 'HOME']),
  key('multimedia', 'Multimedia', 'f20', area(452, 992, 560, 1036), ['M']),
  key('clear', 'Clear', 'backspace', area(436, 1038, 576, 1090), ['BACK_SPACE', 'DELETE']),
];
'123456789'.split('').forEach((d, i) => keys.push(key(d, d, d, pad(i % 3, Math.floor(i / 3)), [d, 'NUMPAD' + d])));
keys.push(
  key('star', '*', 'f9', pad(0, 3), ['F9', 'MULTIPLY']),
  key('0', '0', '0', pad(1, 3), ['0', 'NUMPAD0']),
  key('hash', '#', 'f10', pad(2, 3), ['F10', 'BACK_SLASH']),
  key('power', 'Power', 'f4', null, ['F4']),
  key('volup', 'Volume up', 'f11', null, ['F11', 'ADD']),
  key('voldown', 'Volume down', 'f12', null, ['F12', 'SUBTRACT']),
  key('gallery', 'Gallery', 'f21', null, ['G']),
  key('camera', 'Camera', 'f16', null, ['C'], { half: 'f15' }),
);

const profile = {
  id: 'n82',
  name: 'Nokia N82',
  skin: 'Photo',
  about: '2007 · Symbian S60 3rd Edition, Feature Pack 1',
  engine: { device: 'nokia-n82-rm313', wslDistro: 'Ubuntu', vncDisplay: 3, qmpPort: 4443 },
  art: { width: 338, height: 726 },
  screen: { x: 48, y: 83, w: 240, h: 320 },
  features: ['sms', 'camera', 'gps', 'wlan', 'bluetooth', 'radio', 'install', 'typing', 'signal'],
  unlock: 'star',   // the key after the left soft key that opens the key lock
  states: [
    { name: 'upright', label: 'Held upright', image: 'art/phone.png' },
    // the Camera and the Gallery turn the picture: its top is then at the left of the upright screen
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
