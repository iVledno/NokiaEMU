// Writes phone.json for the drawn skin and for the photo skin (the same layout, enlarged: see the end). Key regions were read off art/keypad.png (2 px per art
// unit), so the numbers below are picture pixels and are halved on the way out.
//   node phones/n95-8gb-photo/make-profile.js
const keys = [];
const k = (name, label, qcode, x0, y0, x1, y1, extra = {}) =>
  keys.push({ name, label, qcode, x: x0 / 2, y: y0 / 2, w: (x1 - x0) / 2, h: (y1 - y0) / 2, ...extra });
const hidden = (name, label, qcode, extra = {}) => keys.push({ name, label, qcode, ...extra });

// Later keys win where regions overlap: the black menu / multimedia keys sit on top of the
// silver softkey and call / end keys.
k('lsk', 'Left softkey', 'f5', 55, 880, 228, 938, { pc: ['F5', 'OPEN_BRACKET'] });
k('rsk', 'Right softkey', 'f7', 375, 880, 548, 938, { pc: ['F7', 'CLOSE_BRACKET'] });
k('call', 'Call', 'f2', 55, 938, 135, 1012, { pc: ['F2'] });
k('end', 'End', 'f3', 468, 938, 548, 1012, { pc: ['F3', 'END'] });
k('clear', 'Clear', 'backspace', 375, 985, 468, 1016, { pc: ['BACK_SPACE', 'DELETE'] });
k('menu', 'Menu', 'f8', 108, 915, 226, 985, { pc: ['F8', 'HOME'] });
k('multimedia', 'Multimedia', 'f20', 378, 915, 496, 985, { pc: ['M'] });
k('up', 'Up', 'up', 252, 880, 350, 920, { pc: ['UP'] });
k('down', 'Down', 'down', 252, 985, 350, 1022, { pc: ['DOWN'] });
k('left', 'Left', 'left', 228, 905, 265, 1000, { pc: ['LEFT'] });
k('right', 'Right', 'right', 337, 905, 375, 1000, { pc: ['RIGHT'] });
k('ok', 'Select', 'f6', 265, 920, 337, 985, { pc: ['ENTER', 'F6'] });

const cols = [[92, 228], [232, 372], [376, 512]], rows = [[1108, 1180], [1180, 1242], [1242, 1305], [1305, 1375]];
const pad = [['1', '2', '3'], ['4', '5', '6'], ['7', '8', '9'], ['star', '0', 'hash']];
const q = { star: 'f9', hash: 'f10' }, lab = { star: '*', hash: '#' };
const pc = { star: ['F9', 'MULTIPLY'], hash: ['F10', 'BACK_SLASH'] };
pad.forEach((row, r) => row.forEach((n, c) =>
  k(n, lab[n] || n, q[n] || n, cols[c][0], rows[r][0], cols[c][1], rows[r][1],
    { states: ['keypad'], pc: pc[n] || [n, 'NUMPAD' + n] })));

// Keys the picture does not show: keyboard only.
hidden('power', 'Power', 'f4', { pc: ['F4'] });
hidden('volup', 'Volume up', 'f11', { pc: ['F11', 'ADD'] });
hidden('voldown', 'Volume down', 'f12', { pc: ['F12', 'SUBTRACT'] });
hidden('gallery', 'Gallery', 'f21', { pc: ['G'] });
hidden('camera', 'Camera', 'f16', { half: 'f15', pc: ['C'] });   // two-stage: f15 (focus) goes down first
hidden('play', 'Play / pause', 'audioplay', { pc: ['P'] });
hidden('stop', 'Stop', 'audiostop', { pc: ['O'] });
hidden('prev', 'Previous track', 'audioprev', { pc: ['PAGE_UP'] });
hidden('next', 'Next track', 'audionext', { pc: ['PAGE_DOWN'] });

const profile = {
  id: 'n95-8gb', name: 'Nokia N95 8GB', skin: 'SKIN', about: '2007 \u00b7 Symbian S60 3rd Edition FP1',
  engine: { device: 'nokia-n95-8gb-rm320@35.0.001-v05', wslDistro: 'Ubuntu', vncDisplay: 7, qmpPort: 4447 },
  art: { width: 308, height: 716 },
  screen: { x: 32, y: 66, w: 240, h: 320 },
  states: [
    { name: 'closed', label: 'Slide closed', image: 'art/closed.png', view: { x: 0, y: 0, w: 308, h: 550 }, enterKey: 'f14' },
    { name: 'keypad', label: 'Keypad open', image: 'art/keypad.png', view: { x: 0, y: 0, w: 308, h: 716 }, enterKey: 'f14' },
    { name: 'landscape', label: 'Landscape (media slide)', image: 'art/closed.png', view: { x: 0, y: 0, w: 308, h: 550 }, rotation: 90, enterKey: 'f13' },
  ],
  keys,
};
const one = o => JSON.stringify(o).replace(/([:,])/g, '$1 ').replace(/\{/g, '{ ').replace(/\}/g, ' }');
const write = (dir, p) => require('fs').writeFileSync(require('path').join(dir, 'phone.json'), '{\n' + Object.entries(p).map(([key, v]) =>
  Array.isArray(v) ? ` "${key}": [\n` + v.map(e => '  ' + one(e)).join(',\n') + '\n ]' : ` "${key}": ${one(v)}`).join(',\n') + '\n}\n');

// The drawn skin (phones/n95-8gb) uses the layout above as it is.
write(require('path').join(__dirname, '..', 'n95-8gb'), { ...profile, skin: 'Drawing' });

// The photo skin is the same layout enlarged about the screen, so that the live screen sits inside
// the photo's screen opening with a black border around it (the same numbers as MakeSkin.java).
const R = 430 / 240, PX = 426 / 244, GROW = R / PX, NX = 37, NY = 73;
const OX = 32 + (507 + 213 - 120 * PX - 504) / R, OY = 66 + (132.5 + 568.75 / 2 - 160 * PX - 129) / R;
const r2 = v => Math.round(v * 100) / 100;
const view = h => ({ x: 0, y: 0, w: 317, h });
write(__dirname, {
  ...profile, skin: 'Photo', art: { width: 317, height: 736 }, screen: { x: NX, y: NY, w: 240, h: 320 },
  states: profile.states.map(s => ({ ...s, view: view(s.name === 'keypad' ? 736 : 565) })),
  keys: keys.map(key => key.x === undefined ? key
    : { ...key, x: r2(NX + (key.x - OX) * GROW), y: r2(NY + (key.y - OY) * GROW), w: r2(key.w * GROW), h: r2(key.h * GROW) }),
});
console.log('wrote phone.json (' + keys.length + ' keys) for both skins');
