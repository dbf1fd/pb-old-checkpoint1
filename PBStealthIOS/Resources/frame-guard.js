/* Patches the game guard inside the same-origin match iframe (/bundle/match/index.html).
   The main-frame WKUserScript runtime is forMainFrameOnly, so without this the iframe
   loads the unpatched guard, g0 stays false, and the match never publishes window.__pb. */
(function () {
  "use strict";
  try {
    if (window === window.top) return;
    var host = String((location && location.hostname) || "").toLowerCase();
    if (!(host === "shootingpoint.xyz" || host.endsWith(".shootingpoint.xyz"))) return;
    if (window.__pbGuardPatched) return;
    var pre = window.__pbGuardPreload;
    if (!pre || !pre.file || !pre.src) return;
    try { delete window.__pbGuardPreload; } catch (e0) { window.__pbGuardPreload = null; }

    function exprEnd(src, eq) {
      var depth = 0, quote = "";
      for (var i = eq + 1; i < src.length; i++) {
        var ch = src[i];
        if (quote) {
          if (ch === "\\") i++;
          else if (ch === quote) quote = "";
          continue;
        }
        if (ch === '"' || ch === "'" || ch === "`") { quote = ch; continue; }
        if (ch === "(" || ch === "[" || ch === "{") depth++;
        else if (ch === ")" || ch === "]" || ch === "}") depth--;
        else if (depth === 0 && (ch === "," || ch === ";")) return i;
      }
      return src.length;
    }

    function patchGuardSource(src) {
      var s = src;
      var allowNeedle = "(?:\\d+|__cf.*|";
      if (s.indexOf(allowNeedle) >= 0) {
        s = s.replace(allowNeedle, "(?:__pb.*|\\d+|__cf.*|");
      }

      var flagPatterns = [
        /const\s+([A-Za-z_$][\w$]*)\s*=\s*typeof\s+location\s*!==[^;,]{0,160}?location\s*\[\s*[^\]]*\+\s*["']me["']\s*\]/,
        /const\s+([A-Za-z_$][\w$]*)\s*=\s*typeof\s+location\s*!==[^;,]{0,160}?location\s*\.\s*hostname/,
        /const\s+([A-Za-z_$][\w$]*)\s*=\s*typeof\s+location\s*!==\s*[A-Za-z_$][\w$]*\(\d+\)\s*&&\s*[A-Za-z_$][\w$]*\(location\[[A-Za-z_$][\w$]*\(\d+\)\]\)/
      ];
      var flagPatched = false;
      for (var fi = 0; fi < flagPatterns.length; fi++) {
        var m = flagPatterns[fi].exec(s);
        if (!m) continue;
        var eq = s.indexOf("=", m.index);
        if (eq < 0) continue;
        var end = exprEnd(s, eq);
        if (end <= eq) continue;
        s = s.slice(0, eq + 1) + "!0" + s.slice(end);
        flagPatched = true;
        break;
      }
      if (!flagPatched) return null;

      s = s.replace(/(^|[^\w$.])debugger\s*;?/g, "$1");
      s = s.replace(/(\)try\{)([A-Za-z_$][\w$]*)\(window\)(\}catch)/g, "$1void 0$3");
      return s;
    }

    var patched = patchGuardSource(String(pre.src));
    if (patched === null) return;
    var base = "https://shootingpoint.xyz/bundle/";
    patched = patched.replace(/(from\s*|import\s*)(["'])\.\//g, "$1$2" + base);
    var blobUrl = URL.createObjectURL(new Blob([patched], { type: "text/javascript" }));
    var map = { imports: {} };
    map.imports[base + pre.file] = blobUrl;
    map.imports["/bundle/" + pre.file] = blobUrl;
    var im = document.createElement("script");
    im.type = "importmap";
    im.textContent = JSON.stringify(map);
    var done = false;
    function install() {
      if (done || !im) return true;
      var root = document.head || document.documentElement;
      if (!root) return false;
      root.appendChild(im);
      done = true;
      im = null;
      window.__pbGuardPatched = String(pre.file);
      return true;
    }
    if (!install()) {
      /* WebKit usually has documentElement at document start; if not, insert the map
         as soon as the parser creates it (before the deferred module script runs). */
      try {
        var mo = new MutationObserver(function () {
          if (install()) { try { mo.disconnect(); } catch (eM) {} }
        });
        mo.observe(document, { childList: true, subtree: true });
      } catch (eO) {}
      var tries = 0;
      var iv = setInterval(function () {
        if (install() || ++tries > 200) { try { clearInterval(iv); } catch (eI) {} }
      }, 1);
    }
  } catch (e) {}
})();
