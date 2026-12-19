// Draws the Nokia 5800 XpressMusic as a vector picture and renders it to PNG with headless Chrome or Edge.
//   node phones/5800-xm/art/make-art.js
// Writes phone.svg and phone.png (SCALE px per art unit).
// One art unit is one phone pixel: the screen is 360x640 at (54,128) on a 468x1004 canvas, which is the real
// phone's proportion (111 x 51.7 mm with a 3.2 inch 16:9 screen). The key regions are in ../phone.json.
const fs = require('fs');
const path = require('path');
const { execFileSync } = require('child_process');

const W = 468, H = 1004, SCALE = 3;
const here = __dirname;
const font = `font-family="'Segoe UI','Arial',sans-serif"`;
const SX = 54, SY = 128, SW = 360, SH = 640;

const defs = `
<defs>
  <linearGradient id="rim" x1="0" y1="0" x2="1" y2="0">
    <stop offset="0" stop-color="#5c0b10"/><stop offset="0.05" stop-color="#d11f2a"/><stop offset="0.12" stop-color="#8e1119"/>
    <stop offset="0.88" stop-color="#8e1119"/><stop offset="0.95" stop-color="#d11f2a"/><stop offset="1" stop-color="#5c0b10"/>
  </linearGradient>
  <linearGradient id="face" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#2b2c30"/><stop offset="0.08" stop-color="#17181a"/><stop offset="0.9" stop-color="#0b0b0d"/><stop offset="1" stop-color="#18181b"/>
  </linearGradient>
  <linearGradient id="sheen" x1="0" y1="0" x2="1" y2="1">
    <stop offset="0" stop-color="#fff" stop-opacity="0.10"/><stop offset="0.35" stop-color="#fff" stop-opacity="0.02"/><stop offset="1" stop-color="#fff" stop-opacity="0"/>
  </linearGradient>
  <linearGradient id="keyG" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#7be08a"/><stop offset="0.5" stop-color="#2fae47"/><stop offset="1" stop-color="#1c7a30"/></linearGradient>
  <linearGradient id="keyR" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#ff8a80"/><stop offset="0.5" stop-color="#e0342f"/><stop offset="1" stop-color="#9c1b18"/></linearGradient>
  <linearGradient id="keyW" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#ffffff"/><stop offset="0.5" stop-color="#d9dbe0"/><stop offset="1" stop-color="#9da1a9"/></linearGradient>
  <linearGradient id="slot" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#050506"/><stop offset="1" stop-color="#2a2b2f"/></linearGradient>
  <radialGradient id="lens" cx="0.4" cy="0.35" r="0.7"><stop offset="0" stop-color="#3b4a66"/><stop offset="0.5" stop-color="#101520"/><stop offset="1" stop-color="#000"/></radialGradient>
  <filter id="soft" x="-20%" y="-20%" width="140%" height="140%"><feGaussianBlur stdDeviation="1.2"/></filter>
</defs>`;

function key(x, y, w, h, fill, icon) {
  return `<g>
  <rect x="${x - 1.5}" y="${y - 1.5}" width="${w + 3}" height="${h + 3}" rx="${h / 2 + 1.5}" fill="#000"/>
  <rect x="${x}" y="${y}" width="${w}" height="${h}" rx="${h / 2}" fill="url(#${fill})"/>
  <rect x="${x + 4}" y="${y + 1.5}" width="${w - 8}" height="${h * 0.38}" rx="${h * 0.19}" fill="#fff" opacity="0.28"/>
  ${icon}</g>`;
}

// a telephone handset, drawn lying (call) or hung up (end)
function handset(cx, cy, colour, hung) {
  const p = `M -13 2 C -13 -5 -7 -7 0 -7 C 7 -7 13 -5 13 2 L 13 4 C 13 5.5 12 6 10.5 6 L 7.5 6 C 6.3 6 5.5 5.3 5.5 4 L 5.5 1.5 C 2 0.5 -2 0.5 -5.5 1.5 L -5.5 4 C -5.5 5.3 -6.3 6 -7.5 6 L -10.5 6 C -12 6 -13 5.5 -13 4 Z`;
  return `<path d="${p}" transform="translate(${cx} ${cy}) rotate(${hung ? 0 : -135}) scale(0.8)" fill="${colour}"/>`;
}

function body() {
  const ky = 884, kh = 26;
  return `
  <!-- the coloured band round the phone, then the glossy black front -->
  <rect x="1" y="1" width="${W - 2}" height="${H - 2}" rx="40" fill="#000" opacity="0.55" filter="url(#soft)"/>
  <rect x="3" y="3" width="${W - 6}" height="${H - 6}" rx="38" fill="url(#rim)"/>
  <rect x="3" y="3" width="${W - 6}" height="${H - 6}" rx="38" fill="none" stroke="#000" stroke-opacity="0.6" stroke-width="1.5"/>
  <rect x="11" y="11" width="${W - 22}" height="${H - 22}" rx="31" fill="url(#face)"/>
  <rect x="11" y="11" width="${W - 22}" height="${H - 22}" rx="31" fill="url(#sheen)"/>
  <rect x="11.5" y="11.5" width="${W - 23}" height="${H - 23}" rx="30.5" fill="none" stroke="#fff" stroke-opacity="0.10"/>

  <!-- earpiece, sensors, front camera -->
  <rect x="${W / 2 - 46}" y="40" width="92" height="9" rx="4.5" fill="url(#slot)" stroke="#3a3b40" stroke-width="0.8"/>
  ${Array.from({ length: 14 }, (_, i) => `<circle cx="${W / 2 - 39 + i * 6}" cy="44.5" r="1.3" fill="#2f3035"/>`).join('')}
  <rect x="${W / 2 + 62}" y="41" width="16" height="7" rx="3.5" fill="#0a0a0c" stroke="#2c2d31" stroke-width="0.6"/>
  <circle cx="${W - 70}" cy="44.5" r="7.5" fill="#050506" stroke="#33343a" stroke-width="1"/>
  <circle cx="${W - 70}" cy="44.5" r="4.2" fill="url(#lens)"/>
  <circle cx="${W - 71.5}" cy="43" r="1.1" fill="#9fb4d8" opacity="0.8"/>

  <!-- NOKIA, and the touch key that opens the media bar -->
  <text x="${SX + 2}" y="104" ${font} font-size="25" font-weight="700" letter-spacing="3.2" fill="#e9eaee">NOKIA</text>
  <g transform="translate(${SX + SW - 30} 86)" fill="none" stroke="#cfd2d8" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
    <rect x="0" y="0" width="28" height="22" rx="4"/>
    <path d="M 11 6 L 11 16 L 19 11 Z" fill="#cfd2d8" stroke="none"/>
  </g>

  <!-- the screen: a thin frame, the glass -->
  <rect x="${SX - 7}" y="${SY - 7}" width="${SW + 14}" height="${SH + 14}" rx="7" fill="#050506" stroke="#2b2c31" stroke-width="1"/>
  <rect x="${SX}" y="${SY}" width="${SW}" height="${SH}" fill="#000"/>

  <!-- XpressMusic, and the three keys -->
  <text x="${W / 2}" y="826" ${font} font-size="15" font-style="italic" letter-spacing="0.6" text-anchor="middle" fill="#b9bcc4"><tspan fill="#e23a3a" font-weight="700">X</tspan>press<tspan font-weight="700">Music</tspan></text>
  ${key(62, ky, 96, kh, 'keyG', handset(110, ky + kh / 2 + 1, '#0c3d17', false))}
  ${key(186, ky, 96, kh, 'keyW', `<g fill="none" stroke="#4b4f58" stroke-width="2.2"><rect x="224" y="${ky + 6}" width="13" height="13" rx="2.5"/><path d="M 237 ${ky + 12.5} q 7 -8 7 0 q 0 8 -7 0" /></g>`)}
  ${key(310, ky, 96, kh, 'keyR', handset(358, ky + kh / 2 + 1.5, '#4d0b09', true))}

  <!-- microphone -->
  <circle cx="${W / 2}" cy="${H - 34}" r="2.2" fill="#000" stroke="#2e2f34" stroke-width="0.8"/>`;
}

const s = `<svg xmlns="http://www.w3.org/2000/svg" width="${W}" height="${H}" viewBox="0 0 ${W} ${H}">${defs}${body()}
</svg>`;
fs.writeFileSync(path.join(here, 'phone.svg'), s);
const browsers = ['C:/Program Files/Google/Chrome/Application/chrome.exe', 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
  'C:/Program Files/Microsoft/Edge/Application/msedge.exe'].filter(p => fs.existsSync(p));
if (!browsers.length) { console.log('Chrome or Edge not found: wrote phone.svg only'); process.exit(0); }
const html = path.join(here, '_phone.html');
fs.writeFileSync(html, `<!doctype html><html><body style="margin:0;background:transparent;overflow:hidden">${s}</body></html>`);
const png = path.join(here, 'phone.png');
fs.rmSync(png, { force: true });
for (const exe of browsers) {                       // a browser that is busy elsewhere may write nothing: try the next
  try {
    execFileSync(exe, ['--headless=new', `--user-data-dir=${path.join(require('os').tmpdir(), 'nokiaemu-art')}`, '--no-first-run', '--disable-gpu',
      '--hide-scrollbars', '--default-background-color=00000000', `--force-device-scale-factor=${SCALE}`, `--window-size=${W},${H}`,
      `--screenshot=${png}`, 'file:///' + html.replace(/\\/g, '/')], { stdio: 'ignore' });
  } catch (e) { /* next */ }
  if (fs.existsSync(png)) break;
}
fs.unlinkSync(html);
console.log(fs.existsSync(png) ? 'rendered ' + png : 'no browser could render ' + png);
