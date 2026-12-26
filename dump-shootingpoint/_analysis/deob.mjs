import fs from 'node:fs';
import path from 'node:path';

const BUNDLE = 'C:/Users/YoruDekD/Documents/PB-old-checkpoint1/dump-shootingpoint/resources/shootingpoint.xyz/bundle';
const OUT = 'C:/Users/YoruDekD/Documents/PB-old-checkpoint1/dump-shootingpoint/_analysis';

function extractAndDecode(file) {
  const src = fs.readFileSync(file, 'utf8');
  const uStart = src.indexOf('function U(){');
  if (uStart < 0) return null;
  const aStart = src.indexOf('[', uStart);
  const aEnd = src.indexOf(']', aStart);
  const arr = JSON.parse(src.slice(aStart, aEnd + 1));
  const abc = 'abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789+/=';
  function dec(b64) {
    let s = '', tmp = 0, l = 0;
    for (let k = 0; k < b64.length; k++) {
      const w = abc.indexOf(b64.charAt(k));
      if (w < 0) continue;
      tmp = (l % 4) ? tmp * 64 + w : w;
      const cond = l % 4;
      l++;
      if (cond) s += String.fromCharCode(255 & (tmp >> (-2 * l & 6)));
    }
    let u = '';
    for (let k = 0; k < s.length; k++) u += '%' + s.charCodeAt(k).toString(16).padStart(2, '0');
    try { return decodeURIComponent(u); } catch { return s; }
  }
  // find parser checksum target from the IIFE argument: })(U,NNNNN)
  const m = src.match(/\}\)\(U,\s*(\d+)\)/);
  const target = m ? Number(m[1]) : null;
  let n = arr.slice();
  const Lget = (i) => dec(n[i - 336]);
  function cs() {
    const g = (k) => parseInt(Lget(k));
    return -g(759)/1 + g(857)/2 + g(429)/3 * (-g(481)/4) + g(783)/5 * (g(469)/6) + g(892)/7 + -g(825)/8 * (-g(443)/9) + -g(620)/10 * (g(585)/11);
  }
  let shifts = 0;
  if (target !== null) {
    while (shifts < 3000) {
      let val; try { val = cs(); } catch { val = NaN; }
      if (val === target) break;
      n.push(n.shift()); shifts++;
    }
  }
  const map = new Map();
  n.forEach((s, i) => map.set(i + 336, dec(s)));
  return { src, map, shifts };
}

function deob(src, map) {
  // collect aliases to decoder (c = L)
  const aliases = new Set(['L', 'c']);
  // global: const c=L; also maybe const x=L
  const reAssign = /(?:^|[;,({\s])(?:const|let|var)?\s*([A-Za-z_$][\w$]*)\s*=\s*([A-Za-z_$][\w$]*)\s*(?=[;,)\]}])/g;
  let changed = true;
  const assignList = [];
  for (const m of src.matchAll(reAssign)) assignList.push([m[1], m[2]]);
  while (changed) {
    changed = false;
    for (const [lhs, rhs] of assignList) {
      if (aliases.has(rhs) && !aliases.has(lhs)) { aliases.add(lhs); changed = true; }
    }
  }
  let out = src;
  // replace decoder calls for any alias with numeric arg 336..925
  const aliasAlt = [...aliases].map(a => a.replace(/[$]/g, '\\$')).join('|');
  const reCall = new RegExp('\\b(' + aliasAlt + ')\\(\\s*(\\d{3})\\s*\\)', 'g');
  out = out.replace(reCall, (full, id, num) => {
    const k = Number(num);
    if (map.has(k)) return JSON.stringify(map.get(k));
    return full;
  });
  return { out, aliases: [...aliases] };
}

fs.mkdirSync(OUT, { recursive: true });
const files = fs.readdirSync(BUNDLE).filter(f => f.endsWith('.js'));
const report = [];
for (const f of files) {
  const full = path.join(BUNDLE, f);
  let dec = null;
  try { dec = extractAndDecode(full); } catch { dec = null; }
  if (!dec) continue;
  const { out, aliases } = deob(dec.src, dec.map);
  fs.writeFileSync(path.join(OUT, f.replace(/\.js$/, '.deob.js')), out, 'utf8');
  report.push({ file: f, strings: dec.map.size, shifts: dec.shifts, aliases: aliases.length });
}
console.log(JSON.stringify(report, null, 2));
