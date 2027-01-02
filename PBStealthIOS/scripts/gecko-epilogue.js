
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
          var _pbInstalled = false;
          var _pbInstall = function () {
            if (_pbInstalled || !_pbIm) return true;
            var r = document.head || document.documentElement;
            if (!r) return false;
            r.appendChild(_pbIm);
            _pbInstalled = true;
            _pbIm = null;
            window.__pbGuardPatched = String(_pbPre.file);
            return true;
          };
          if (!_pbInstall()) {
            try {
              var _pbMo = new MutationObserver(function () {
                if (_pbInstall()) { try { _pbMo.disconnect(); } catch (eM) {} }
              });
              _pbMo.observe(document, { childList: true, subtree: true });
            } catch (eO) {}
            var _pbTries = 0;
            var _pbIv = setInterval(function () {
              if (_pbInstall() || ++_pbTries > 200) { try { clearInterval(_pbIv); } catch (eI) {} }
            }, 1);
          }
        }
      }
    }
  } catch (ePre) {}

  try {
    window.__pbGeckoBridge.ready();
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
