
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
