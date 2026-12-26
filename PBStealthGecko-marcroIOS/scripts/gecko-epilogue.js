
  try {
    var _pbPre = window.__pbGuardPreload;
    if (_pbPre) {
      try { delete window.__pbGuardPreload; } catch (e0) { window.__pbGuardPreload = null; }
      var _pbHost = String((location && location.hostname) || "").toLowerCase();
      if ((_pbHost === "shootingpoint.xyz" || _pbHost.endsWith(".shootingpoint.xyz")) &&
          _pbPre.file && _pbPre.src && typeof patchGuardSource === "function") {
        var _pbPatched = patchGuardSource(String(_pbPre.src));
        if (_pbPatched !== null) {
          var _pbBase = "https://shootingpoint.xyz/bundle/";
          _pbPatched = _pbPatched.replace(/(from\s*|import\s*)(["'])\.\//g, "$1$2" + _pbBase);
          var _pbBlobUrl = URL.createObjectURL(new Blob([_pbPatched], { type: "text/javascript" }));
          var _pbMap = { imports: {} };
          _pbMap.imports[_pbBase + _pbPre.file] = _pbBlobUrl;
          _pbMap.imports["/bundle/" + _pbPre.file] = _pbBlobUrl;
          var _pbIm = document.createElement("script");
          _pbIm.type = "importmap";
          _pbIm.textContent = JSON.stringify(_pbMap);
          var _pbRoot = document.head || document.documentElement;
          if (_pbRoot) _pbRoot.appendChild(_pbIm);
          /* No page global: state stays behind the bridge closure. */
          try { if (window.__pbGeckoBridge && window.__pbGeckoBridge.setPatched) window.__pbGeckoBridge.setPatched(_pbPre.file); } catch (eSet) {}
          /* Self-cleaning channel: the import map node and the blob URL are the only
             DOM/resource traces this build leaves, so both go away shortly after the
             guard module has resolved (DEV_PLAN AC-1 / Phase 5.1 branch B). */
          try {
            setTimeout(function () {
              try { if (_pbIm.parentNode) _pbIm.parentNode.removeChild(_pbIm); } catch (eRm) {}
              try { URL.revokeObjectURL(_pbBlobUrl); } catch (eRv) {}
            }, 8000);
          } catch (eCl) {}
        }
      }
    }
  } catch (ePre) {}

  try {
    try { window.__pbGeckoBridge.ready(); } catch (eRdy) {}
    try { delete window.__pbUnlockFps; } catch (eU) { try { window.__pbUnlockFps = undefined; } catch (eU2) {} }
    window.addEventListener("pagehide", function () { window.__pbGeckoBridge.gone(); }, true);
    try {
      var _pbGuardTimer = setInterval(function () {
        try { window.__pbGeckoBridge.scanGuard(); } catch (e) {}
      }, 500);
      setTimeout(function () {
        try { clearInterval(_pbGuardTimer); } catch (e) {}
        try { window.__pbGeckoBridge.scanGuard(); } catch (e) {}
      }, 30000);
    } catch (e) {}
  } catch (e) {}
})();
