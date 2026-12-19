// Draws the Nokia 5800 XpressMusic as a vector picture and renders it to PNG with headless Chrome or Edge.
//   node phones/5800-xm/art/make-art.js
// Writes phone.svg and phone.png (SCALE px per art unit).
// One art unit is one phone pixel: the screen is 360x640 at (54,181) on a 468x1004 canvas. The layout follows
// a product photograph of the black phone part for part (the photo itself is not in this repository), drawn
// again as shapes so that it stays sharp at any size. The key regions are in ../phone.json.
const fs = require('fs');
const path = require('path');
const { execFileSync } = require('child_process');

const W = 468, H = 1004, SCALE = 4;
const here = __dirname;
const font = `font-family="'Segoe UI','Arial',sans-serif"`;
const SX = 54, SY = 181, SW = 360, SH = 640;

const defs = `
<defs>
  <!-- the body: black gloss, lighter where the edge turns to the light -->
  <linearGradient id="bodyV" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#3a3a3d"/><stop offset="0.035" stop-color="#151517"/><stop offset="0.5" stop-color="#060607"/>
    <stop offset="0.955" stop-color="#101012"/><stop offset="1" stop-color="#2c2c2f"/>
  </linearGradient>
  <linearGradient id="bodyH" x1="0" y1="0" x2="1" y2="0">
    <stop offset="0" stop-color="#6b6b70" stop-opacity="0.85"/><stop offset="0.03" stop-color="#1c1c1f" stop-opacity="0.5"/>
    <stop offset="0.075" stop-color="#000" stop-opacity="0"/><stop offset="0.925" stop-color="#000" stop-opacity="0"/>
    <stop offset="0.97" stop-color="#1c1c1f" stop-opacity="0.5"/><stop offset="1" stop-color="#5c5c61" stop-opacity="0.85"/>
  </linearGradient>
  <linearGradient id="rimLine" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#d7d7dc"/><stop offset="0.12" stop-color="#8a8a90"/><stop offset="0.5" stop-color="#55555a"/>
    <stop offset="0.9" stop-color="#77777c"/><stop offset="1" stop-color="#b9b9be"/>
  </linearGradient>
  <!-- the front window: dark glass over the whole face, grey towards the top as in the photograph -->
  <linearGradient id="glass" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#3b3b3e"/><stop offset="0.10" stop-color="#2a2a2d"/><stop offset="0.17" stop-color="#19191b"/>
    <stop offset="0.84" stop-color="#0b0b0c"/><stop offset="0.93" stop-color="#161618"/><stop offset="1" stop-color="#232325"/>
  </linearGradient>
  <linearGradient id="sheen" x1="0" y1="0" x2="1" y2="0.55">
    <stop offset="0" stop-color="#fff" stop-opacity="0.13"/><stop offset="0.28" stop-color="#fff" stop-opacity="0.05"/>
    <stop offset="0.5" stop-color="#fff" stop-opacity="0"/>
  </linearGradient>
  <linearGradient id="lowGlow" x1="0" y1="1" x2="0.9" y2="0">
    <stop offset="0" stop-color="#fff" stop-opacity="0.16"/><stop offset="0.3" stop-color="#fff" stop-opacity="0.03"/><stop offset="0.5" stop-color="#fff" stop-opacity="0"/>
  </linearGradient>
  <linearGradient id="keyBar" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#050505"/><stop offset="0.55" stop-color="#17171a"/><stop offset="1" stop-color="#2d2d31"/>
  </linearGradient>
  <linearGradient id="keyEdge" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#55555a"/><stop offset="0.5" stop-color="#9c9ca2"/><stop offset="1" stop-color="#e4e4e8"/>
  </linearGradient>
  <linearGradient id="dashG" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stop-color="#2fd35a"/><stop offset="1" stop-color="#11913a"/></linearGradient>
  <linearGradient id="dashR" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stop-color="#c63a34"/><stop offset="1" stop-color="#f0655c"/></linearGradient>
  <radialGradient id="lens" cx="0.42" cy="0.38" r="0.7"><stop offset="0" stop-color="#5a3d52"/><stop offset="0.45" stop-color="#1b1420"/><stop offset="1" stop-color="#000"/></radialGradient>
  <radialGradient id="lensRing" cx="0.5" cy="0.5" r="0.5"><stop offset="0.7" stop-color="#1a1a1c"/><stop offset="0.86" stop-color="#6a6a6f"/><stop offset="1" stop-color="#232326"/></radialGradient>
  <filter id="soft" x="-20%" y="-20%" width="140%" height="140%"><feGaussianBlur stdDeviation="1.6"/></filter>
  <filter id="glow" x="-50%" y="-200%" width="200%" height="500%"><feGaussianBlur stdDeviation="1.4"/></filter>
  <clipPath id="faceClip"><rect x="21" y="37" width="426" height="930" rx="50"/></clipPath>
</defs>`;

// one of the three keys under the screen: a dark glossy bar with a bright edge and a coloured dash of light
function key(x, w, round, dash, dx, dw) {
  const y = 873, h = 25;
  const r = (l) => l ? h / 2 : 2.5;
  const shape = (ix, iy, iw, ih) => {
    const rl = Math.max(0, r(round === 'l') - (ix - x)), rr = Math.max(0, r(round === 'r') - (ix - x));
    return `M ${ix + rl} ${iy} H ${ix + iw - rr} A ${rr} ${rr} 0 0 1 ${ix + iw} ${iy + rr} V ${iy + ih - rr} A ${rr} ${rr} 0 0 1 ${ix + iw - rr} ${iy + ih}
      H ${ix + rl} A ${rl} ${rl} 0 0 1 ${ix} ${iy + ih - rl} V ${iy + rl} A ${rl} ${rl} 0 0 1 ${ix + rl} ${iy} Z`;
  };
  return `<g>
  <path d="${shape(x, y, w, h)}" fill="url(#keyEdge)"/>
  <path d="${shape(x + 1.3, y + 1.3, w - 2.6, h - 2.6)}" fill="url(#keyBar)"/>
  <rect x="${dx - 2}" y="${y + h / 2 - 3.2}" width="${dw + 4}" height="6.4" rx="3.2" fill="${dash === 'W' ? '#fff' : dash === 'G' ? '#2fd35a' : '#f0655c'}" opacity="0.45" filter="url(#glow)"/>
  <rect x="${dx}" y="${y + h / 2 - 2.1}" width="${dw}" height="4.2" rx="2.1" fill="${dash === 'W' ? '#f4f4f6' : `url(#dash${dash})`}"/>
  </g>`;
}

function body() {
  return `
  <!-- the shell -->
  <rect x="4" y="5" width="${W - 8}" height="${H - 8}" rx="72" fill="#000" opacity="0.5" filter="url(#soft)"/>
  <rect x="3" y="3" width="${W - 6}" height="${H - 6}" rx="72" fill="url(#bodyV)"/>
  <rect x="3" y="3" width="${W - 6}" height="${H - 6}" rx="72" fill="url(#bodyH)"/>
  <rect x="3.6" y="3.6" width="${W - 7.2}" height="${H - 7.2}" rx="71.4" fill="none" stroke="#000" stroke-width="1.2"/>
  <rect x="10" y="11" width="${W - 20}" height="${H - 22}" rx="66" fill="none" stroke="url(#rimLine)" stroke-width="1.1" opacity="0.55"/>

  <!-- the front window -->
  <rect x="19.5" y="35.5" width="429" height="933" rx="51.5" fill="#000"/>
  <rect x="21" y="37" width="426" height="930" rx="50" fill="url(#glass)"/>
  <g clip-path="url(#faceClip)">
    <path d="M 21 37 H 300 L 150 430 H 21 Z" fill="url(#sheen)"/>
    <path d="M 21 967 V 790 Q 120 880 300 967 Z" fill="url(#lowGlow)"/>
  </g>
  <rect x="21.6" y="37.6" width="424.8" height="928.8" rx="49.4" fill="none" stroke="url(#rimLine)" stroke-width="1.2" opacity="0.8"/>

  <!-- earpiece, sensors, second camera -->
  <rect x="219" y="70" width="29" height="10" rx="5" fill="#000" stroke="#4a4a4e" stroke-width="0.8"/>
  <rect x="289" y="66" width="7" height="17" rx="2" fill="#0a0a0b" stroke="#3a3a3d" stroke-width="0.7"/>
  <rect x="290.6" y="69" width="3.8" height="5" rx="1" fill="#2c2c30"/>
  <rect x="311" y="66" width="22" height="15" rx="2.5" fill="#101012" stroke="#333336" stroke-width="0.6"/>
  <circle cx="387" cy="75" r="15.5" fill="url(#lensRing)"/>
  <circle cx="387" cy="75" r="9.5" fill="#050505"/>
  <circle cx="387" cy="75" r="6.2" fill="url(#lens)"/>
  <circle cx="385" cy="73" r="1.5" fill="#c9a9c4" opacity="0.8"/>

  <!-- NOKIA, XpressMusic and the media key -->
  <text x="71" y="145" ${font} font-size="19.5" font-weight="700" letter-spacing="1.9" fill="#d5d5d9" textLength="89" lengthAdjust="spacingAndGlyphs">NOKIA</text>
  <text x="248" y="144.5" ${font} font-size="16.5" letter-spacing="-0.2" fill="#e2e2e6" textLength="94" lengthAdjust="spacingAndGlyphs">Xpress<tspan font-weight="700">Music</tspan></text>
  <g transform="translate(360 123)">
    <rect x="0" y="0" width="32" height="29" rx="7" fill="#0a0a0b" stroke="#c9c9ce" stroke-width="1.7"/>
    <g fill="#e6e6ea">
      ${[[7, 9.5], [7, 14.5], [7, 19.5], [11.5, 12], [11.5, 17], [16, 9.5], [16, 14.5], [16, 19.5]].map(([x, y]) => `<circle cx="${x}" cy="${y}" r="1.25"/>`).join('')}
      <path d="M 19.5 8.5 L 26.5 14.5 L 19.5 20.5 Z"/>
    </g>
  </g>

  <!-- the screen -->
  <rect x="${SX - 1.5}" y="${SY - 1.5}" width="${SW + 3}" height="${SH + 3}" fill="#050505" stroke="#262629" stroke-width="0.8"/>
  <rect x="${SX}" y="${SY}" width="${SW}" height="${SH}" fill="#000"/>

  <!-- call, menu, end -->
  <rect x="74" y="869.5" width="324" height="32" rx="16" fill="#000" opacity="0.75"/>
  ${key(77, 96, 'l', 'G', 92, 42)}
  ${key(177, 120, '', 'W', 219, 35)}
  ${key(301, 95, 'r', 'R', 339, 34)}`;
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
