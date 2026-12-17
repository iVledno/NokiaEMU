// Draws the Nokia N95 8GB as a vector picture and renders it to PNG with headless Edge.
//   node phones/n95-8gb/art/make-art.js
// Writes closed.svg / keypad.svg and closed.png / keypad.png (SCALE px per art unit).
// One art unit is one phone pixel: the screen is 240x320 at (32,66) on a 308x716 canvas. The
// layout follows a photograph of the phone part for part, so the key regions in ../phone.json
// fit both this drawing and the optional photo skin (phones/n95-8gb-photo).
const fs = require('fs');
const path = require('path');
const { execFileSync } = require('child_process');

const W = 308, H = 716, SCALE = 4;
const here = __dirname;
const font = `font-family="'Segoe UI','Arial',sans-serif"`;

const defs = `
<defs>
  <linearGradient id="face" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#3a3b40"/><stop offset="0.09" stop-color="#2c2d31"/>
    <stop offset="0.16" stop-color="#1a1a1d"/><stop offset="0.7" stop-color="#0d0d0f"/><stop offset="1" stop-color="#121214"/>
  </linearGradient>
  <linearGradient id="edge" x1="0" y1="0" x2="1" y2="0">
    <stop offset="0" stop-color="#000" stop-opacity="0.75"/><stop offset="0.035" stop-color="#000" stop-opacity="0"/>
    <stop offset="0.965" stop-color="#000" stop-opacity="0"/><stop offset="1" stop-color="#000" stop-opacity="0.75"/>
  </linearGradient>
  <linearGradient id="sheen" x1="0" y1="0" x2="1" y2="1">
    <stop offset="0" stop-color="#fff" stop-opacity="0.07"/><stop offset="0.4" stop-color="#fff" stop-opacity="0.015"/>
    <stop offset="1" stop-color="#fff" stop-opacity="0"/>
  </linearGradient>
  <linearGradient id="silver" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#e9e2d3"/><stop offset="0.3" stop-color="#c4b9a3"/>
    <stop offset="0.7" stop-color="#a59a84"/><stop offset="1" stop-color="#7d7361"/>
  </linearGradient>
  <linearGradient id="silverLow" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#bdb29c"/><stop offset="0.6" stop-color="#a99e88"/><stop offset="1" stop-color="#6f6656"/>
  </linearGradient>
  <linearGradient id="facetT" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#f3eee4"/><stop offset="1" stop-color="#cdc3b0"/></linearGradient>
  <linearGradient id="facetB" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#b3a892"/><stop offset="1" stop-color="#d9d0bf"/></linearGradient>
  <linearGradient id="facetL" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stop-color="#dcd3c2"/><stop offset="1" stop-color="#b9ae99"/></linearGradient>
  <linearGradient id="facetR" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stop-color="#a99e89"/><stop offset="1" stop-color="#cbc1ad"/></linearGradient>
  <linearGradient id="blackKey" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#2d2e33"/><stop offset="0.32" stop-color="#0e0e10"/><stop offset="1" stop-color="#050506"/>
  </linearGradient>
  <linearGradient id="keyGloss" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#fff" stop-opacity="0.2"/><stop offset="1" stop-color="#fff" stop-opacity="0"/>
  </linearGradient>
  <linearGradient id="slide" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#060607"/><stop offset="0.2" stop-color="#17171a"/><stop offset="1" stop-color="#0c0c0e"/>
  </linearGradient>
  <linearGradient id="rail" x1="0" y1="0" x2="1" y2="0">
    <stop offset="0" stop-color="#2b2c30"/><stop offset="0.5" stop-color="#141416"/><stop offset="1" stop-color="#1d1e21"/>
  </linearGradient>
  <linearGradient id="padKey" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#26272b"/><stop offset="0.45" stop-color="#101012"/><stop offset="1" stop-color="#060607"/>
  </linearGradient>
  <linearGradient id="earpiece" x1="0" y1="0" x2="0" y2="1">
    <stop offset="0" stop-color="#8e9096"/><stop offset="0.5" stop-color="#d9dbdf"/><stop offset="1" stop-color="#7c7e84"/>
  </linearGradient>
  <radialGradient id="sensor" cx="0.5" cy="0.5" r="0.6">
    <stop offset="0" stop-color="#f3e3c2"/><stop offset="0.55" stop-color="#c9b38c"/><stop offset="1" stop-color="#7e6d52"/>
  </radialGradient>
  <radialGradient id="lens" cx="0.42" cy="0.4" r="0.6">
    <stop offset="0" stop-color="#3d4350"/><stop offset="0.35" stop-color="#14161b"/><stop offset="1" stop-color="#020203"/>
  </radialGradient>
  <linearGradient id="camBody" x1="0" y1="0" x2="1" y2="1">
    <stop offset="0" stop-color="#2f3035"/><stop offset="0.5" stop-color="#0c0c0e"/><stop offset="1" stop-color="#1b1b1e"/>
  </linearGradient>
  <linearGradient id="sideKey" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stop-color="#77797f"/><stop offset="1" stop-color="#e4e6ea"/></linearGradient>
  <filter id="blur1"><feGaussianBlur stdDeviation="0.7"/></filter>
  <filter id="blur2"><feGaussianBlur stdDeviation="1.6"/></filter>
  <filter id="glow"><feGaussianBlur stdDeviation="1.1"/></filter>
  <clipPath id="bodyClip"><path d="${bodyPath()}"/></clipPath>
</defs>`;

/** The front half: square shoulders, the camera housing rising a little above the top edge. */
function bodyPath() {
  return 'M17 11 H204 C208 11 209 8 213 8 H246 C250 8 251 11 255 11 H291 a7 7 0 0 1 7 7 V520 ' +
    'C298 534 290 542 276 542 H32 C18 542 10 534 10 520 V18 a7 7 0 0 1 7 -7z';
}

function swirl() {
  // the menu key's mark: two hooked strokes and a dot, light blue
  return `<g fill="none" stroke-linecap="round">
    <g stroke="#27a8ff" stroke-width="3.2" opacity="0.55" filter="url(#glow)">
      <path d="M-3.8 -6.2 c3.4 -2 6.6 0.2 6.4 3.4"/><path d="M3.8 6.2 c-3.4 2 -6.6 -0.2 -6.4 -3.4"/></g>
    <g stroke="#4fc0ff" stroke-width="2.1">
      <path d="M-3.8 -6.2 c3.4 -2 6.6 0.2 6.4 3.4"/><path d="M3.8 6.2 c-3.4 2 -6.6 -0.2 -6.4 -3.4"/></g>
    <circle cx="-2.6" cy="0.6" r="1.5" fill="#6fd0ff" stroke="none"/><circle cx="2.4" cy="-0.4" r="1.1" fill="#3aa9ee" stroke="none"/>
  </g>`;
}

function keyPod() {
  const L = 27, R = 274, T = 439, B = 511;
  return `
  <!-- recess the keys sit in -->
  <path d="M${L + 10} ${T - 2.5} H${R - 10} a12.5 12.5 0 0 1 12.5 12.5 V${B - 10} a12.5 12.5 0 0 1 -12.5 12.5 H${L + 10} a12.5 12.5 0 0 1 -12.5 -12.5 V${T + 10} a12.5 12.5 0 0 1 12.5 -12.5z" fill="#020203"/>

  <rect x="27" y="505" width="247" height="10" rx="5" fill="#000" opacity="0.6" filter="url(#blur2)"/>
  <!-- left softkey (top) and call key (below), silver -->
  <path d="M${L + 10} ${T} H115 V467 H${L} V${T + 10} a10 10 0 0 1 10 -10z" fill="url(#silver)"/>
  <path d="M${L} 469 H66 V${B - 1} H${L + 11} a11 11 0 0 1 -11 -11z" fill="url(#silverLow)"/>
  <path d="M${L + 10} ${T + 0.6} H115" stroke="#fff" stroke-opacity="0.7" stroke-width="0.8"/>
  <path d="M36 458 v-4 a8 8 0 0 1 8 -8 h14" fill="none" stroke="#5aa7dd" stroke-width="2" stroke-linecap="round"/>
  <path d="M35 482 v10 a8 8 0 0 0 8 8 h12" fill="none" stroke="#1f9a4c" stroke-width="2.2" stroke-linecap="round"/>
  <!-- edit key strip -->
  <path d="M68 493 H115 V${B} H72 a4 4 0 0 1 -4 -4z" fill="url(#silverLow)"/>
  <g transform="translate(90,502.5) rotate(-42)" opacity="0.55"><rect x="-5" y="-1.3" width="7.5" height="2.6" fill="#f6f2ea"/><path d="M2.5 -1.3l3.3 1.3l-3.3 1.3z" fill="#f6f2ea"/></g>

  <!-- right softkey, end key, clear key -->
  <path d="M${R - 10} ${T} H186 V467 H${R} V${T + 10} a10 10 0 0 0 -10 -10z" fill="url(#silver)"/>
  <path d="M${R} 469 H235 V${B - 1} H${R - 11} a11 11 0 0 0 11 -11z" fill="url(#silverLow)"/>
  <path d="M${R - 10} ${T + 0.6} H186" stroke="#fff" stroke-opacity="0.7" stroke-width="0.8"/>
  <path d="M265 458 v-4 a8 8 0 0 0 -8 -8 h-14" fill="none" stroke="#5aa7dd" stroke-width="2" stroke-linecap="round"/>
  <path d="M266 482 v10 a8 8 0 0 1 -8 8 h-12" fill="none" stroke="#c9302c" stroke-width="2.2" stroke-linecap="round"/>
  <path d="M252 493 h8" stroke="#c9302c" stroke-width="2" stroke-linecap="round"/>
  <path d="M233 493 H186 V${B} H229 a4 4 0 0 0 4 -4z" fill="url(#silverLow)"/>
  <text x="212" y="506" ${font} font-size="8.5" font-weight="600" fill="#f6f2ea" opacity="0.6" text-anchor="middle">C</text>

  <!-- the two black keys that overlap the silver ones -->
  ${blackKey(54, 457.5, 59, 35)}
  <g transform="translate(83,474.5)">${swirl()}</g>
  ${blackKey(188, 457.5, 59, 35)}
  <g transform="translate(217.5,474.5)" fill="none" stroke="#f1f2f4" stroke-width="1.1" stroke-linejoin="round" stroke-linecap="round">
    <path d="M-2.6 -6.2 L0 -8.6 L2.6 -6.2 M-2.6 6.2 L0 8.6 L2.6 6.2 M-6.2 -2.6 L-8.6 0 L-6.2 2.6 M6.2 -2.6 L8.6 0 L6.2 2.6"/>
    <path d="M-3.4 0 L0 -3.4 L3.4 0 L0 3.4z" stroke-width="0.9"/>
  </g>

  <!-- navigation key: four bevelled silver sides around the black select key -->
  <rect x="113.5" y="436.5" width="76" height="78" rx="20" fill="#020203"/>
  <clipPath id="navClip"><rect x="116" y="439" width="71" height="73" rx="18"/></clipPath>
  <g clip-path="url(#navClip)">
    <path d="M116 439.5 H187 L165 458 H138z" fill="url(#facetT)"/>
    <path d="M116 511.5 H187 L165 493 H138z" fill="url(#facetB)"/>
    <path d="M116 439.5 V511.5 L138 493 V458z" fill="url(#facetL)"/>
    <path d="M187 439.5 V511.5 L165 493 V458z" fill="url(#facetR)"/>
    <path d="M116 439.5 L138 458 M187 439.5 L165 458 M116 511.5 L138 493 M187 511.5 L165 493" stroke="#8d8370" stroke-width="0.7" opacity="0.8"/>
    <rect x="116" y="439" width="71" height="73" rx="18" fill="none" stroke="#fff" stroke-opacity="0.55" stroke-width="1.2"/>
  </g>
  <rect x="147" y="446.2" width="9" height="1.6" rx="0.8" fill="#fff" opacity="0.95"/>
  <rect x="147" y="503.4" width="9" height="1.6" rx="0.8" fill="#fff" opacity="0.95"/>
  <rect x="121.6" y="471" width="1.6" height="9" rx="0.8" fill="#fff" opacity="0.95"/>
  <rect x="179.8" y="471" width="1.6" height="9" rx="0.8" fill="#fff" opacity="0.95"/>
  <rect x="131.5" y="456.5" width="40" height="38" rx="8" fill="#030304"/>
  <rect x="134" y="459" width="35" height="33" rx="6.5" fill="url(#blackKey)" stroke="#6d7077" stroke-width="1.1"/>
  <rect x="138.5" y="463.5" width="26" height="24" rx="4" fill="#060607" stroke="#1d1e21" stroke-width="0.8"/>
  <rect x="136" y="460.4" width="31" height="9" rx="5" fill="url(#keyGloss)" opacity="0.5"/>
  `;
}

/** The maker's name, drawn as shapes: its lettering is not a font we have. */
function wordmark(x, y) {
  const st = 'fill="none" stroke="#e4e5e8" stroke-width="3.7" stroke-linejoin="miter" stroke-miterlimit="8"';
  return `<clipPath id="wm"><rect x="${x - 1}" y="${y}" width="72" height="11.5"/></clipPath>
  <g clip-path="url(#wm)"><g transform="translate(${x},${y})">
    <path d="M1.85 12 V-1.2 L11.15 12.7 V-0.5" ${st}/>
    <rect x="17.35" y="1.85" width="11.3" height="7.8" rx="3.3" ${st}/>
    <path d="M35.35 -0.5 V12 M46.6 -1 L38.6 5.75 L46.6 12.5" ${st}/>
    <path d="M50.9 -0.5 V12" ${st}/>
    <path d="M55.6 13 L62.6 0.6 L69.6 13" ${st}/>
    <path d="M59 8.6 H66.2" fill="none" stroke="#e4e5e8" stroke-width="2.3"/>
  </g></g>`;
}

function blackKey(x, y, w, h) {
  return `
  <rect x="${x - 1.2}" y="${y - 1.2}" width="${w + 2.4}" height="${h + 2.4}" rx="8" fill="#020203"/>
  <rect x="${x}" y="${y}" width="${w}" height="${h}" rx="7" fill="url(#blackKey)"/>
  <path d="M${x + 6} ${y + 2.2} H${x + w - 6} a5 5 0 0 1 4.6 3.2 C${x + w * 0.7} ${y + 11} ${x + w * 0.3} ${y + 11} ${x + 1.4} ${y + 5.4} a5 5 0 0 1 4.6 -3.2z" fill="url(#keyGloss)"/>`;
}

function body() {
  return `
  <!-- side keys peeking out on the right edge -->
  <rect x="296.5" y="164" width="4" height="34" rx="1.6" fill="url(#sideKey)"/>
  <rect x="296.5" y="306" width="4" height="22" rx="1.6" fill="url(#sideKey)"/>
  <rect x="296.5" y="414" width="4" height="38" rx="1.6" fill="url(#sideKey)"/>

  <path d="${bodyPath()}" fill="url(#face)"/>
  <g clip-path="url(#bodyClip)">
    <rect x="10" y="8" width="288" height="536" fill="url(#edge)"/>
    <rect x="10" y="8" width="288" height="536" fill="url(#sheen)"/>
    <!-- the lighter band across the top, as on the real phone -->
    <path d="M10 8 H298 V50 C230 60 80 60 10 50z" fill="#fff" opacity="0.035"/>
    <path d="M10 11.6 H298" stroke="#6a6c72" stroke-width="1" opacity="0.7"/>
    <!-- lower lip: the front half ends in a shallow curve, the back half shows under it -->
    <path d="M10 519 C60 532 248 532 298 519 V544 H10z" fill="#070708"/>
    <path d="M10 519 C60 532 248 532 298 519" fill="none" stroke="#4a4b50" stroke-width="1.1"/>
    <path d="M10 521.5 C60 534.5 248 534.5 298 521.5" fill="none" stroke="#000" stroke-width="1.4" opacity="0.8"/>
    <path d="M14 536 C70 541 238 541 294 536" fill="none" stroke="#2a2b2f" stroke-width="0.9"/>
  </g>
  <g clip-path="url(#bodyClip)"><path d="${bodyPath()}" fill="none" stroke="#55575d" stroke-width="2.2" opacity="0.55"/>
  <path d="${bodyPath()}" fill="none" stroke="#000" stroke-width="1" opacity="0.9"/></g>

  <!-- model mark -->
  <text x="29.5" y="38.6" ${font} font-size="9.6" font-weight="600" fill="#84868c" letter-spacing="-0.25">N95 8GB</text>

  <!-- earpiece -->
  <rect x="130.5" y="23.5" width="45" height="19" rx="9.5" fill="#09090a" stroke="#4b4c51" stroke-width="0.9"/>
  <rect x="135.5" y="28" width="35" height="10" rx="5" fill="url(#earpiece)"/>
  <path d="M141 33 H165" stroke="#5c5e64" stroke-width="2.6" stroke-dasharray="1.1 1.5" opacity="0.75"/>
  <rect x="135.5" y="28" width="35" height="10" rx="5" fill="none" stroke="#000" stroke-opacity="0.5" stroke-width="0.7"/>

  <!-- light sensor -->
  <rect x="185.5" y="25.5" width="17" height="17" rx="3" fill="#18181a" stroke="#000" stroke-width="0.8"/>
  <rect x="187.5" y="27.5" width="13" height="13" rx="2.2" fill="url(#sensor)"/>
  <circle cx="194" cy="34" r="3.6" fill="#fff3d6" opacity="0.55" filter="url(#blur1)"/>

  <!-- front camera housing -->
  <rect x="208" y="12.5" width="44" height="41" rx="9" fill="#050506"/>
  <rect x="210" y="14" width="40" height="37.5" rx="8" fill="url(#camBody)" stroke="#3c3d42" stroke-width="0.8"/>
  <rect x="214.5" y="18" width="31" height="29.5" rx="6.5" fill="#08080a" stroke="#000" stroke-width="0.8"/>
  <circle cx="230" cy="33" r="8.6" fill="url(#lens)" stroke="#25262a" stroke-width="1"/>
  <circle cx="230" cy="33" r="4.2" fill="#050608" stroke="#2f323a" stroke-width="0.8"/>
  <circle cx="230" cy="33" r="1.5" fill="#1b2230"/>
  <circle cx="227.6" cy="30.6" r="1" fill="#cfd6e4" opacity="0.8"/>
  <circle cx="232.2" cy="35" r="0.6" fill="#9aa6bd" opacity="0.7"/>

  <!-- glossy screen window; the app paints the live screen on the inner rectangle -->
  <rect x="25" y="58.5" width="254" height="335" rx="5" fill="#040405" stroke="#27282c" stroke-width="0.9"/>
  <rect x="30.5" y="64.5" width="243" height="323" rx="2" fill="#000"/>
  <rect x="32" y="66" width="240" height="320" fill="#050507"/>

  <!-- wordmark -->
  ${wordmark(118, 406.5)}

  ${keyPod()}
  `;
}

function keypad() {
  const cols = [[46.5, 113.5], [116, 185.5], [188, 256]];
  const rows = [[556, 591.5], [592.5, 623], [624, 654], [655, 690.5]];
  const labels = [
    [['1', 'oo'], ['2', 'abc'], ['3', 'def']],
    [['4', 'ghi'], ['5', 'jkl'], ['6', 'mno']],
    [['7', 'pqrs'], ['8', 'tuv'], ['9', 'wxyz']],
    [['*', '+'], ['0', ''], ['#', '']],
  ];
  let s = `
  <!-- the back half, slid down -->
  <path d="M6 520 H298 V690 C298 700 292 705 282 705 H22 C12 705 6 700 6 690z" fill="url(#slide)"/>
  <rect x="6" y="520" width="16" height="176" fill="url(#rail)"/>
  <rect x="282" y="520" width="16" height="176" fill="url(#rail)"/>
  <rect x="21" y="545" width="23" height="152" fill="#101012" stroke="#000" stroke-width="0.8"/>
  <rect x="258.5" y="545" width="23" height="152" fill="#101012" stroke="#000" stroke-width="0.8"/>
  <path d="M21 586 H44 M258.5 586 H281.5" stroke="#000" stroke-width="1.2"/>
  <path d="M21 587.2 H44 M258.5 587.2 H281.5" stroke="#2d2e32" stroke-width="0.6"/>
  <rect x="296" y="584" width="3.4" height="60" rx="1.4" fill="url(#sideKey)"/>
  <rect x="44.5" y="538" width="213" height="16" fill="#0b0b0d"/>
  <path d="M44.5 538.6 H257.5" stroke="#2a2b2f" stroke-width="0.8"/>
  <path d="M22 694 C80 700 224 700 282 694 V705 H22z" fill="#060607"/>
  <path d="M26 696.5 C82 702 222 702 278 696.5" fill="none" stroke="#3a3b40" stroke-width="0.9"/>
  <!-- key bed -->
  <path d="M45 554 H257.5 V676 a17 17 0 0 1 -17 17 H62 a17 17 0 0 1 -17 -17z" fill="#020203"/>`;
  rows.forEach(([y0, y1], r) => cols.forEach(([x0, x1], c) => {
    const w = x1 - x0, h = y1 - y0;
    // the two bottom corner keys follow the bed's round corners
    const bl = r === 3 && c === 0 ? 15 : 3, br = r === 3 && c === 2 ? 15 : 3, tl = r === 0 && c === 0 ? 5 : 3, tr = r === 0 && c === 2 ? 5 : 3;
    const d = `M${x0 + tl} ${y0} H${x1 - tr} a${tr} ${tr} 0 0 1 ${tr} ${tr} V${y1 - br} a${br} ${br} 0 0 1 ${-br} ${br} H${x0 + bl} a${bl} ${bl} 0 0 1 ${-bl} ${-bl} V${y0 + tl} a${tl} ${tl} 0 0 1 ${tl} ${-tl}z`;
    const [digit, letters] = labels[r][c];
    const cy = y0 + h / 2;
    s += `
  <path d="${d}" fill="url(#padKey)"/>
  <path d="M${x0 + 5} ${y0 + 1.5} H${x1 - 5} C${x1 - 3} ${y0 + 9} ${x1 - 16} ${y0 + 12.5} ${x0 + w / 2} ${y0 + 12.5} C${x0 + 16} ${y0 + 12.5} ${x0 + 3} ${y0 + 9} ${x0 + 5} ${y0 + 1.5}z" fill="url(#keyGloss)" opacity="0.55"/>
  <path d="M${x0 + 4} ${y1 - 0.7} H${x1 - 4}" stroke="#34353a" stroke-width="0.7" opacity="${r === 3 ? 0 : 0.9}"/>`;
    const big = `${font} font-size="16.5" font-weight="600" fill="#f4f5f7"`;
    const small = `${font} font-size="9.2" font-weight="600" fill="#e6e8ec"`;
    if (c === 0) {
      s += `<text x="${x0 + 26}" y="${cy + 5.4}" ${big} text-anchor="middle">${digit === '*' ? '' : digit}</text>`;
      if (digit === '*') s += star(x0 + 26, cy - 0.5);
      if (letters === 'oo') s += `<g fill="none" stroke="#e6e8ec" stroke-width="1.2"><circle cx="${x0 + 40.3}" cy="${cy + 3.2}" r="2"/><circle cx="${x0 + 46.3}" cy="${cy + 3.2}" r="2"/><path d="M${x0 + 40.3} ${cy + 5.2} h6"/></g>`;
      else s += `<text x="${x0 + 37}" y="${cy + 6.2}" ${small}>${letters}</text>`;
    } else if (c === 1) {
      s += `<text x="${x0 + 26.5}" y="${cy + 5.6}" ${big} text-anchor="middle">${digit}</text>`;
      if (digit === '0') {
        s += `<path d="M${x0 + 37} ${cy + 5} v3 h9 v-3" fill="none" stroke="#e6e8ec" stroke-width="1.2"/>
  <g transform="translate(${x0 + 41.5},${cy - 4.5})"><path d="M-6 1 a6 5 0 0 1 12 0 a6 4 0 0 1 -12 0z" fill="#1d7fd6"/><path d="M-3 -1.5 c2 -2.4 5 -1 4 1.4 c-0.8 1.8 -3.6 1.2 -4.6 2.8" fill="none" stroke="#cfeaff" stroke-width="1.1" stroke-linecap="round"/></g>`;
      } else s += `<text x="${x0 + 36}" y="${cy + 6.4}" ${small}>${letters}</text>`;
      if (digit === '5') s += `<rect x="${x0 + 5.2}" y="${cy - 3.2}" width="1.6" height="7.4" rx="0.8" fill="#000" stroke="#3a3b40" stroke-width="0.5"/><rect x="${x1 - 6.8}" y="${cy - 3.2}" width="1.6" height="7.4" rx="0.8" fill="#000" stroke="#3a3b40" stroke-width="0.5"/>`;
    } else {
      s += `<text x="${x0 + 40.5}" y="${cy + 5.4}" ${big} text-anchor="middle">${digit}</text>`;
      if (digit === '#') s += `<path d="M${x0 + 21} ${cy + 1.2} l3.4 -3.6 l3.4 3.6 h-1.9 v3.4 h-3 v-3.4z" fill="none" stroke="#e6e8ec" stroke-width="1" stroke-linejoin="round"/>`;
      else s += `<text x="${x0 + 31}" y="${cy + 6.2}" ${small} text-anchor="end">${letters}</text>`;
    }
  }));
  return s;
}

function star(cx, cy) {
  let s = `<g stroke="#f4f5f7" stroke-width="2.1" stroke-linecap="round">`;
  for (const a of [90, 30, 150]) {
    const dx = 5 * Math.cos(a * Math.PI / 180), dy = 5 * Math.sin(a * Math.PI / 180);
    s += `<path d="M${(cx - dx).toFixed(2)} ${(cy - dy).toFixed(2)} L${(cx + dx).toFixed(2)} ${(cy + dy).toFixed(2)}"/>`;
  }
  return s + `</g>`;
}

function svg(state) {
  return `<svg xmlns="http://www.w3.org/2000/svg" width="${W}" height="${H}" viewBox="0 0 ${W} ${H}">${defs}
  ${state === 'keypad' ? keypad() : ''}
  ${body()}
</svg>`;
}

const edge = ['C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe', 'C:/Program Files/Microsoft/Edge/Application/msedge.exe']
  .find(p => fs.existsSync(p));
for (const state of ['closed', 'keypad']) {
  const s = svg(state);
  fs.writeFileSync(path.join(here, state + '.svg'), s);
  if (!edge) { console.log('Edge not found: wrote ' + state + '.svg only'); continue; }
  const html = path.join(here, '_' + state + '.html');
  fs.writeFileSync(html, `<!doctype html><html><body style="margin:0;background:transparent;overflow:hidden">${s}</body></html>`);
  const png = path.join(here, state + '.png');
  execFileSync(edge, ['--headless=new', '--disable-gpu', '--hide-scrollbars', '--default-background-color=00000000',
    `--force-device-scale-factor=${SCALE}`, `--window-size=${W},${H}`, `--screenshot=${png}`, 'file:///' + html.replace(/\\/g, '/')],
    { stdio: 'ignore' });
  fs.unlinkSync(html);
  console.log('rendered ' + png);
}
