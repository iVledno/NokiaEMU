// Writes phone.json for the E71 photo skin. Run with: node phones/e71-photo/make-profile.js
//
// Key areas are measured on the finished art at two pixels per art unit and given here in those pixels (so a
// value here is twice the art unit; one art unit is one phone pixel, see prep.py). The key codes are the ones
// the engine's E71 key map (models/nokia-e71-rm346/keymap.toml, engine patch 0026) gives the PC keys.
//
// The firmware decides what each key of the phone's keyboard writes, and this firmware (200.21.118) does not
// follow the lettering of the photographed phone everywhere: the key marked "? !" has no key code that writes
// anything, so it is left out, and Fn with a letter writes this firmware's symbols (Fn Q is !, Fn I is ?).
const fs = require('fs');
const path = require('path');

const r2 = v => Math.round(v * 100) / 100;
const area = (x1, y1, x2, y2) => ({ x: r2(x1 / 2), y: r2(y1 / 2), w: r2((x2 - x1) / 2), h: r2((y2 - y1) / 2) });
const key = (name, label, qcode, a, pc, more) => Object.assign({ name, label, qcode }, a || {}, more || {}, { pc: pc || [] });

const colX = [60, 127, 194, 261, 328, 396, 463, 530, 597, 665, 732];     // the ten columns of the keyboard
const rowY = [950, 1042, 1132, 1226, 1322];
const cell = (c, r, span) => area(colX[c] + 1, rowY[r] + 1, colX[c + (span || 1)] - 1, rowY[r + 1] - 1);

const keys = [
  key('lsk', 'Left selection key', 'f5', area(70, 778, 300, 815), ['F5', 'OPEN_BRACKET']),
  key('rsk', 'Right selection key', 'f7', area(490, 778, 725, 815), ['F7', 'CLOSE_BRACKET']),
  key('call', 'Call', 'f2', area(60, 906, 300, 946), ['F2']),
  key('end', 'End', 'f3', area(490, 906, 735, 946), ['F3', 'END']),
  key('home', 'Home', 'f8', area(126, 816, 212, 905), ['F8', 'HOME']),
  key('calendar', 'Calendar', 'f13', area(213, 816, 299, 905), ['F9']),
  key('contacts', 'Contacts', 'f14', area(491, 816, 577, 905), ['F10']),
  key('email', 'E-mail', 'f15', area(578, 816, 665, 905), ['F1']),
  key('up', 'Up', 'up', area(312, 778, 482, 812), ['UP']),
  key('down', 'Down', 'down', area(312, 908, 482, 942), ['DOWN']),
  key('left', 'Left', 'left', area(305, 812, 338, 908), ['LEFT']),
  key('right', 'Right', 'right', area(454, 812, 488, 908), ['RIGHT']),
  key('ok', 'Select', 'f6', area(338, 812, 454, 908), ['ENTER', 'F6']),
];
['qwertyuiop', 'asdfghjkl', 'zxcvbnm'].forEach((row, r) =>
  row.split('').forEach((ch, c) => keys.push(key(ch, ch.toUpperCase(), ch, cell(c, r)))));
keys.push(
  key('clear', 'Backspace', 'backspace', cell(9, 1), ['BACK_SPACE', 'DELETE']),
  key('comma', ', ;', 'comma', cell(7, 2)),
  key('dot', '. :', 'dot', cell(8, 2)),
  key('enter', 'Enter', 'kp_enter', cell(9, 2)),
  key('fn', 'Fn', 'alt_r', cell(0, 3)),
  key('shift', 'Shift', 'shift', cell(1, 3)),
  key('at', '@', 'slash', cell(2, 3)),
  key('space', 'Space', 'spc', cell(3, 3, 4)),
  key('apostrophe', "'", 'apostrophe', cell(7, 3)),
  key('chr', 'Chr', 'ctrl', cell(9, 3)),
  key('power', 'Power', 'f4', null, ['F4']),
  key('volup', 'Volume up', 'f11', null, ['F11', 'ADD']),
  key('voldown', 'Volume down', 'f12', null, ['F12', 'SUBTRACT']),
);

const profile = {
  id: 'e71',
  name: 'Nokia E71',
  skin: 'Photo',
  about: '2008 · Symbian S60 3rd Edition, Feature Pack 1',
  engine: { device: 'nokia-e71-rm346@200.21.118', wslDistro: 'Ubuntu', vncDisplay: 4, qmpPort: 4444 },
  art: { width: 392, height: 758 },
  screen: { x: 38, y: 125, w: 320, h: 240 },
  features: ['sms', 'camera', 'gps', 'wlan', 'bluetooth', 'radio', 'install', 'typing', 'qwerty', 'signal'],
  unlock: 'fn',   // the key after the left soft key that opens the key lock
  states: [{ name: 'upright', label: 'Held upright', image: 'art/phone.png' }],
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
