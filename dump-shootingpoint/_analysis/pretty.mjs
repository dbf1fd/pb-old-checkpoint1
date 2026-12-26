import fs from 'node:fs';
for (const f of process.argv.slice(2)) {
  const s = fs.readFileSync(f, 'utf8');
  let out = '', inStr = null, esc = false, depth = 0, line = '';
  const flush = () => { if (line.trim()) out += '  '.repeat(depth) + line.trim() + '\n'; line = ''; };
  for (let i = 0; i < s.length; i++) {
    const ch = s[i];
    if (inStr) { line += ch; if (esc) esc = false; else if (ch === '\\') esc = true; else if (ch === inStr) inStr = null; continue; }
    if (ch === '"' || ch === "'" || ch === '\u0060') { inStr = ch; line += ch; continue; }
    if (ch === '{') { line += ch; depth++; flush(); continue; }
    if (ch === '}') { depth = Math.max(0, depth - 1); flush(); line = '}'; flush(); continue; }
    if (ch === ';') { line += ch; flush(); continue; }
    line += ch;
  }
  flush();
  fs.writeFileSync(f.replace(/\.js$/, '.pretty.js'), out, 'utf8');
  console.log(f, '->', out.length);
}
