/*
 * scripts/guard-patch-core.mjs — pure string logic for patching a pb-guard build.
 * Dependency-free so node scripts AND the bg.js service worker could reuse it.
 *
 * patchGuard(src, guardName, indexName) -> { ok, patched, meta } | { ok:false, reason }
 *
 * The three source-level patches (identical to refresh-guard.mjs, v1.78):
 *   1. host flag decl  -> !0   (page exposes window.__pb on non-localhost)
 *   2. `debugger;`     -> void 0 (devtools pause-VM timing probe dies)
 *   3. sendCheatSelfReport body -> {return !1} (9007 never leaves the page)
 */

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
  /* pb-guard-B3kr5Okx+ (split guard build): the hostname string itself moved
     inside the decoder, so both sides are decoder calls:
     const X=typeof location!==f(N)&&G(location[f(M)]),t0=Symbol(...) */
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

/* DEPRECATED - kept out of the pipeline on purpose. The guard's ClientSentinel
   (which would send CHEAT_CLIENT_REQ 9007 via sendCheatSelfReport) is never
   instantiated in pb-guard-CUv-jBdl, while the sink function itself is listed in
   the bundle's pb.attest manifest. Rewriting its body buys no suppression and
   guarantees a 9098 digest mismatch. */
export function killSelfReport(body) {
  const em = body.match(/sendCheatSelfReport\s*:\s*(\w+)/);
  if (!em) return { body, killed: false, fnName: null };
  const fnName = em[1];
  const fd = body.indexOf(`function ${fnName}(`);
  if (fd < 0) return { body, killed: false, fnName };
  const ob = body.indexOf("{", fd);
  let depth = 0, end = -1;
  for (let i = ob; i < body.length; i++) {
    const ch = body[i];
    if (ch === "{") depth++;
    else if (ch === "}") { depth--; if (depth === 0) { end = i; break; } }
  }
  if (ob < 0 || end <= ob) return { body, killed: false, fnName };
  return {
    body: body.slice(0, ob) + "{return !1}" + body.slice(end + 1),
    killed: true,
    fnName,
  };
}

/* Rewrite the patched guard's ESM import statements into top-level dynamic
   imports with origin-absolute URLs. After the DNR redirect the module lives
   on the extension origin (chrome-extension://<id>/guard-patched.js), so any
   relative specifier ("./pb-base-*.js") would resolve to a nonexistent
   extension file and kill the whole import chain — the page never boots.
   Split builds (pb-guard-B3kr5Okx+) import pb-base/vendor-three this way;
   old self-contained builds have no imports and this is a no-op.
   Dynamic origin keeps trycloudflare mirrors working too. */
export function absolutizeImports(patched) {
  const hasImport = /import\s*(?:\{[^}]*\}\s*from\s*)?"[^"]*\.js"/.test(patched);
  if (!hasImport) return patched;
  const ORIGIN =
    '(typeof location!=="undefined"&&/^https?:/i.test(location.origin)?location.origin:"https://shootingpoint.xyz")+"/bundle/"';
  let used = false;
  const B = "__pbB";
  const abs = (file) => `${B}+${JSON.stringify(file.replace(/^\.\//, ""))}`;

  /* import{a as X,b,c as Y} from "./mod.js"  ->  const{a:X,b:b,c:Y}=await import(...) */
  patched = patched.replace(
    /import\s*\{([^}]*)\}\s*from\s*"([^"]+\.js)"\s*;?/g,
    (m, names, file) => {
      used = true;
      const pairs = names.split(",").map((s) => s.trim()).filter(Boolean).map((s) => {
        /* $-aliases are legal export names (i as $x) - \w$ not \w only */
        const as = s.match(/^([A-Za-z_$][\w$]*)\s+as\s+([A-Za-z_$][\w$]*)$/);
        return as ? `${as[1]}:${as[2]}` : `${s}:${s}`;
      });
      return `const{${pairs.join(",")}}=await import(${abs(file)});`;
    },
  );
  /* import DefaultName from "./mod.js"  ->  const DefaultName=(await import(...))["default"] */
  patched = patched.replace(
    /import\s+([A-Za-z_$][\w$]*)\s+from\s*"([^"]+\.js)"\s*;?/g,
    (m, name, file) => { used = true; return `const ${name}=(await import(${abs(file)}))["default"];`; },
  );
  /* side-effect import "./mod.js"  ->  await import(...) */
  patched = patched.replace(
    /import\s*"([^"]+\.js)"\s*;?/g,
    (m, file) => { used = true; return `await import(${abs(file)});`; },
  );

  if (!used) return patched;
  const line = `const ${B}=${ORIGIN};\n`;
  /* keep the header comment on line 1 — bg.js/live-check parse `guard=` from it */
  const head = patched.match(/^\/\*[^\n]*\*\/\n/);
  return head ? patched.replace(head[0], head[0] + line) : line + patched;
}

export function patchGuard(src, guardName, indexName) {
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

  /* strip `debugger;` statements — never inside string literals (the string
     table is base64-ish), and count them so the change is visible. */
  let dbgStripped = 0;
  let body = src.slice(flag.end).replace(/\bdebugger\b\s*;?/g, () => {
    dbgStripped++;
    return "void 0;";
  });

  /* No self-report kill: sendCheatSelfReport's reporter class is never
     constructed in the CUv-jBdl build, and the function IS listed in the
     bundle's own pb.attest manifest — rewriting its body breaks the 9098
     digest for nothing. */

  const patched =
    `/* pb-guard-patched guard=${guardName} build=${indexName} */\n` +
    src.slice(0, flag.eq + 1) +
    "!0" +
    body;

  const before = exportCount(src);
  const after = exportCount(absolutizeImports(patched));
  if (before !== after) {
    return {
      ok: false,
      reason: `export count เปลี่ยน (${before} -> ${after}) — หยุดก่อนเขียน`,
    };
  }

  const final = absolutizeImports(patched);
  return {
    ok: true,
    patched: final,
    meta: {
      flag: flag.name,
      decl: flag.decl,
      dbgStripped,
      exports: after,
      bytes: final.length,
    },
  };
}

/* Guard filename inside an index-*.js bundle / html text. */
export function firstGuardName(text) {
  const m = [...new Set([...String(text).matchAll(/pb-guard-[\w-]+\.js/g)])].map((x) => x[0]);
  return m[0] || null;
}

/* Build marker from a guard-patched.js header. */
export function patchedHeader(text) {
  const m = String(text).slice(0, 400).match(/guard=([\w.-]+\.js)/);
  return m ? m[1] : null;
}
