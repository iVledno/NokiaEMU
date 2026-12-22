// Writes phone.json for the E61 photo skin. Run with: node phones/e61-photo/make-profile.js
//
// Key areas are measured on the picture itself (source/e61.webp, 1280x1920) and given here in its pixels; they
// are turned into art units (one art unit is one phone pixel, see MakeSkinE61.java for the numbers). The key
// codes are the ones the engine's E61 key map (models/nokia-e61-rm89/keymap.toml, engine patch 0039) gives the
// PC keys.
//
// The firmware decides what each key of the phone's keyboard writes, and what was checked in Notes on this
// firmware (3.0633.09.04) is: letters, the digits with the blue arrow key, ", ;" and ". :", both shift keys,
// backspace, enter, space, and Chr (the symbol table). The codes of the "( &", ") /" and "@ '" keys are not
// known: the first two write [ and ] ({ and } with shift), and the third opens the symbol table, where @ is.
// The e-mail key has no code either and is left out.
const fs = require('fs');
const path = require('path');

const S = 663 / 320, X0 = 326 - 32 * S, Y0 = 504.5 - 96 * S;
const r2 = v => Math.round(v * 100) / 100;
const area = (x1, y1, x2, y2) => ({ x: r2((x1 - X0) / S), y: r2((y1 - Y0) / S), w: r2((x2 - x1) / S), h: r2((y2 - y1) / S) });
const key = (name, label, qcode, a, pc, more) => Object.assign({ name, label, qcode }, a || {}, more || {}, { pc: pc || [] });

const colX = i => 297 + 73 * i;                                  // the keyboard's ten columns
const rowY = [[1160, 1245], [1255, 1335], [1345, 1425], [1435, 1500]];
const cell = (c, r) => area(colX(c) + 2, rowY[r][0], colX(c + 1) - 4, rowY[r][1]);

const keys = [
  key('lsk', 'Left selection key', 'f5', area(325, 1032, 510, 1078), ['F5']),
  key('rsk', 'Right selection key', 'f7', area(803, 1032, 990, 1078), ['F7']),
  key('call', 'Call', 'f2', area(325, 1090, 513, 1145), ['F2']),
  key('end', 'End', 'f3', area(803, 1090, 990, 1145), ['F3', 'END']),
  key('menu', 'Menu', 'f8', area(520, 1032, 588, 1148), ['F8', 'HOME']),
  key('up', 'Up', 'up', area(615, 1030, 705, 1068), ['UP']),
  key('down', 'Down', 'down', area(615, 1112, 705, 1150), ['DOWN']),
  key('left', 'Left', 'left', area(595, 1055, 635, 1125), ['LEFT']),
  key('right', 'Right', 'right', area(685, 1055, 725, 1125), ['RIGHT']),
  key('ok', 'Select', 'f6', area(635, 1068, 685, 1112), ['ENTER', 'F6']),
  key('power', 'Power', 'f4', area(916, 360, 1002, 402), ['F4']),
];
['qwertyuiop', 'asdfghjkl', 'zxcvbnm'].forEach((row, r) =>
  row.split('').forEach((ch, c) => keys.push(key(ch, ch.toUpperCase(), ch, cell(c, r)))));
keys.push(
  key('clear', 'Backspace', 'backspace', cell(9, 1), ['BACK_SPACE', 'DELETE']),
  key('comma', ', ;', 'semicolon', cell(7, 2), ['COMMA', 'SEMICOLON']),
  key('dot', '. :', 'apostrophe', cell(8, 2), ['PERIOD']),
  key('enter', 'Enter', 'kp_enter', cell(9, 2)),
  key('fn', 'Blue arrow (digits and blue marks)', 'alt_r', area(300, 1435, 368, 1500)),
  key('shift', 'Shift', 'shift', area(385, 1435, 443, 1500)),
  key('bracketl', '[ {', 'bracket_left', area(455, 1435, 515, 1500), ['OPEN_BRACKET']),
  key('bracketr', '] }', 'bracket_right', area(527, 1435, 588, 1500), ['CLOSE_BRACKET']),
  key('space', 'Space', 'spc', area(600, 1435, 723, 1500)),
  key('symbols', 'Symbols (@ and others)', 'alt', area(735, 1435, 797, 1500)),
  key('ctrl', 'Ctrl', 'ctrl', area(808, 1435, 868, 1500)),
  key('shiftr', 'Shift', 'shift_r', area(880, 1435, 940, 1500)),
  key('chr', 'Chr', 'alt', area(953, 1435, 1020, 1500)),
);

const profile = {
  id: 'e61',
  name: 'Nokia E61',
  skin: 'Photo',
  about: '2006 · Symbian S60 3rd Edition',
  engine: { device: 'nokia-e61-rm89', wslDistro: 'Ubuntu', vncDisplay: 1, qmpPort: 4441 },
  art: { width: 384, height: 626 },
  screen: { x: 32, y: 96, w: 320, h: 240 },
  features: ['sms', 'wlan', 'bluetooth', 'install', 'typing', 'qwerty', 'signal'],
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
