/*
 * scripts/guard-patch-core.mjs — pure string logic for patching a pb-guard build.
 * Dependency-free so node scripts, guard-loader.js, and service workers can reuse it.
 *
 * patchGuard(src, guardName, indexName) -> { ok, patched, meta } | { ok:false, reason }
 *
 * Digest-neutral 4-point patch (exact parity with GuardPatcher.cs & RuntimeSupport.kt):
 *   1. GLOBAL_ALLOW regex: prepend `__pb.*|` so host-flag debug globals are allowed
 *   2. host flag decl -> `!0` (page exposes window.__pb on non-localhost)
 *   3. `debugger` -> `void 0;` (fallback pause-VM probe outside pb.attest)
 *   4. top-level ForeignWatch call `)try{Xt(window)}catch` -> `)try{void 0}catch`
 *
 * Never rewrites any function listed in `globalThis[Symbol.for("pb.attest")]`
 * (including `sendCheatSelfReport`), so 9097/9098 function-source digests hold.
 */

export const ALLOW_NEEDLE = "(?:\\d+|__cf.*|";
export const ALLOW_REPLACE = "(?:__pb.*|\\d+|__cf.*|";
export const DEBUGGER_RE = /(?<![\w$.])debugger\s*;?/g;
export const FOREIGN_WATCH_RE = /(\)try\{)([A-Za-z_$][\w$]*)\(window\)(\}catch)/g;

/* Return the index after the initialiser that ends this const declaration.
   Handles strings and (), [], {} nesting in minified code. */
export function exprEnd(src, eq) {
  let depth = 0;
  let quote = null;
  for (let i = eq + 1; i < src.length; i++) {
    const ch = src[i];
    if (quote) {
      if (ch === "\\") i++;
      else if (ch === quote) quote = null;
      continue;
    }
    if (ch === '"' || ch === "'" || ch === "`") {
      quote = ch;
      continue;
    }
    if (ch === "(" || ch === "[" || ch === "{") depth++;
    else if (ch === ")" || ch === "]" || ch === "}") depth--;
    else if (depth === 0 && (ch === "," || ch === ";")) return i;
  }
  return src.length;
}

export const FLAG_PATTERNS = [
  /* minified with string decoder: location[c(785)+"me"] */
  /const\s+([A-Za-z_$][\w$]*)\s*=\s*typeof\s+location\s*!==[^;,]{0,160}?location\s*\[\s*[^\]]*\+\s*["']me["']\s*\]/g,
  /* plain: location.hostname */
  /const\s+([A-Za-z_$][\w$]*)\s*=\s*typeof\s+location\s*!==[^;,]{0,160}?location\s*\.\s*hostname/g,
  /* pb-guard-B3kr5Okx+ (split guard build): both sides are decoder calls:
     const g0=typeof location!==c(883)&&y0(location[c(492)]) */
  /const\s+([A-Za-z_$][\w$]*)\s*=\s*typeof\s+location\s*!==\s*[A-Za-z_$][\w$]*\(\d+\)\s*&&\s*[A-Za-z_$][\w$]*\(location\[[A-Za-z_$][\w$]*\(\d+\)\]\)/g,
];

export function findFlag(src) {
  for (const re of FLAG_PATTERNS) {
    re.lastIndex = 0;
    const m = re.exec(src);
    if (!m) continue;
    const name = m[1];
    const eq = src.indexOf("=", m.index);
    const end = exprEnd(src, eq);
    return { name, start: m.index, eq, end, decl: src.slice(m.index, end) };
  }
  return null;
}

export function exportCount(src) {
  const m = src.match(/export\{[^}]*\}/g);
  if (!m) return 0;
  return m[m.length - 1].slice(7, -1).split(",").filter(Boolean).length;
}

export function attestList(src) {
  const m = /Symbol\.for\("pb\.attest"\)[\s\S]*?\.set\(\s*"bundle\/[^"]+"\s*,\s*\[([\s\S]*?)\]\s*\)/.exec(src);
  return m ? m[1].split(",").map((s) => s.trim()).filter(Boolean) : [];
}

function insideFn(src, name, index) {
  const esc = name.replace(/\$/g, "\\$");
  const defs = [
    new RegExp(`function\\s+${esc}\\s*\\(`, "g"),
    new RegExp(`(?:const|let|var)\\s+${esc}\\s*=\\s*(?:async\\s*)?function\\b`, "g"),
    new RegExp(`(?:const|let|var)\\s+${esc}\\s*=\\s*(?:async\\s*)?\\(`, "g"),
    new RegExp(`(?:const|let|var)\\s+${esc}\\s*=\\s*[A-Za-z_$][\\w$]*\\s*=>`, "g"),
  ];
  for (const re of defs) {
    let m;
    while ((m = re.exec(src))) {
      const start = m.index;
      const open = src.indexOf("{", start);
      if (open < 0) continue;
      let depth = 0, quote = "";
      for (let i = open; i < src.length; i++) {
        const c = src[i];
        if (quote) {
          if (c === "\\") i++;
          else if (c === quote) quote = "";
          continue;
        }
        if (c === '"' || c === "'" || c === "`") { quote = c; continue; }
        if (c === "{") depth++;
        else if (c === "}") {
          depth--;
          if (depth === 0) {
            if (index >= start && index <= i) return true;
            break;
          }
        }
      }
    }
  }
  return false;
}

/* DEPRECATED - kept exported only so legacy imports do not throw; never called
   by patchGuard because sendCheatSelfReport is listed in pb.attest (9097/9098). */
export function killSelfReport(body) {
  return { body, killed: false, fnName: null };
}

/* Rewrite the patched guard's ESM import statements into top-level dynamic
   imports with origin-absolute URLs so Blob / chrome-extension redirects
   resolve sibling chunks (`./pb-base-*.js`, `./vendor-three-*.js`) cleanly. */
export function absolutizeImports(patched) {
  const hasImport = /import\s*(?:\{[^}]*\}\s*from\s*)?"[^"]*\.js"/.test(patched);
  if (!hasImport) return patched;
  const ORIGIN =
    '(typeof location!=="undefined"&&/^https?:/i.test(location.origin)?location.origin:"https://shootingpoint.xyz")+"/bundle/"';
  let used = false;
  const B = "__pbB";
  const abs = (file) => `${B}+${JSON.stringify(file.replace(/^\.\//, ""))}`;

  patched = patched.replace(
    /import\s*\{([^}]*)\}\s*from\s*"([^"]+\.js)"\s*;?/g,
    (m, names, file) => {
      used = true;
      const pairs = names.split(",").map((s) => s.trim()).filter(Boolean).map((s) => {
        const as = s.match(/^([A-Za-z_$][\w$]*)\s+as\s+([A-Za-z_$][\w$]*)$/);
        return as ? `${as[1]}:${as[2]}` : `${s}:${s}`;
      });
      return `const{${pairs.join(",")}}=await import(${abs(file)});`;
    },
  );
  patched = patched.replace(
    /import\s+([A-Za-z_$][\w$]*)\s+from\s*"([^"]+\.js)"\s*;?/g,
    (m, name, file) => { used = true; return `const ${name}=(await import(${abs(file)}))["default"];`; },
  );
  patched = patched.replace(
    /import\s*"([^"]+\.js)"\s*;?/g,
    (m, file) => { used = true; return `await import(${abs(file)});`; },
  );

  if (!used) return patched;
  const line = `const ${B}=${ORIGIN};\n`;
  const head = patched.match(/^\/\*[^\n]*\*\/\n/);
  return head ? patched.replace(head[0], head[0] + line) : line + patched;
}

export function patchGuard(src, guardName, indexName) {
  if (guardName && typeof guardName === "object") {
    indexName = guardName.index ?? guardName.indexName;
    guardName = guardName.guard ?? guardName.guardName ?? guardName.file;
  }
  guardName = guardName || firstGuardName(src) || "unknown";
  indexName = indexName || "unknown";

  const flag = findFlag(src);
  if (!flag) {
    const i = src.search(/hostname|["']me["']/);
    return {
      ok: false,
      reason:
        "หารูปแบบ host flag ไม่เจอ — ตรวจ guard ด้วยมือ" +
        (i >= 0 ? `\nnear: ${src.slice(Math.max(0, i - 200), i + 200)}` : ""),
    };
  }

  /* Verify none of our 4 edit anchors land inside an attested function body */
  const listed = attestList(src);
  if (listed.length > 0) {
    const anchors = [["host-flag", flag.start]];
    const allowAt = src.indexOf(ALLOW_NEEDLE);
    if (allowAt >= 0) anchors.push(["global-allow", allowAt]);
    for (const m of src.matchAll(DEBUGGER_RE)) anchors.push(["debugger", m.index]);
    for (const m of src.matchAll(FOREIGN_WATCH_RE)) anchors.push(["foreign-watch", m.index]);
    for (const [label, at] of anchors) {
      const hits = listed.filter((fn) => insideFn(src, fn, at));
      if (hits.length > 0) {
        return {
          ok: false,
          reason: `จุดแก้ ${label} ทับฟังก์ชันใน pb.attest (${hits.join(", ")}) — หยุดเพื่อกัน 9098 mismatch`,
        };
      }
    }
  }

  let s = src;
  let allowPatched = false;
  if (s.includes(ALLOW_NEEDLE)) {
    s = s.replace(ALLOW_NEEDLE, ALLOW_REPLACE);
    allowPatched = true;
  }

  const flag2 = findFlag(s);
  if (!flag2) {
    return { ok: false, reason: "หา host flag หลังแก้ allowlist ไม่เจอ" };
  }
  s = s.slice(0, flag2.eq + 1) + "!0" + s.slice(flag2.end);

  let dbgStripped = 0;
  s = s.replace(DEBUGGER_RE, () => {
    dbgStripped++;
    return "void 0;";
  });

  let foreignWatchPatched = 0;
  s = s.replace(FOREIGN_WATCH_RE, (m, pre, fn, post) => {
    foreignWatchPatched++;
    return `${pre}void 0${post}`;
  });

  const patched = `/* pb-guard-patched guard=${guardName} build=${indexName} */\n` + s;

  const before = exportCount(src);
  const final = absolutizeImports(patched);
  const after = exportCount(final);
  if (before !== after) {
    return {
      ok: false,
      reason: `export count เปลี่ยน (${before} -> ${after}) — หยุดก่อนเขียน`,
    };
  }

  return {
    ok: true,
    patched: final,
    meta: {
      flag: flag.name,
      decl: flag.decl,
      allowPatched,
      dbgStripped,
      foreignWatchPatched,
      reportKilled: false,
      reportFn: null,
      attested: listed.length,
      exports: after,
      bytes: final.length,
    },
  };
}

/* Guard filename inside an index-*.js bundle / html text. */
export function firstGuardName(text) {
  const s = String(text);
  const att = /Symbol\.for\("pb\.attest"\)[\s\S]{0,200}?\.set\(\s*"bundle\/([A-Za-z0-9_-]+\.js)"/.exec(s);
  if (att) return att[1];
  const m = [...new Set([...s.matchAll(/(?:pb-guard|slotCore)-[\w-]+\.js/g)])].map((x) => x[0]);
  return m[0] || null;
}

/* Build marker from a guard-patched.js header. */
export function patchedHeader(text) {
  const m = String(text).slice(0, 400).match(/guard=([\w.-]+\.js)/);
  return m ? m[1] : null;
}
