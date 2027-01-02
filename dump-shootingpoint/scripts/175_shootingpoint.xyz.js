
      // [RECRIADO] (2026-11-16, owner: "the APK: connect a mouse and the view spins") The Android app (PBMBApp 2.2.0+) posts its mouse-capture
      // port right after the page has loaded, which is BEFORE boot.ts has run (assetBoot.ts awaits the asset inventory first): a listener
      // added there missed the message, the app's capture was never used and the free mouse spun the view at the screen edge. Keep the
      // port here, the first thing the page does; nativePointer.ts takes it at boot and answers the app.
      (function () {
        if (!/\bPBMBApp\//.test(navigator.userAgent)) return;
        window.addEventListener("message", function (e) {
          if (window.__pbPortLive || e.source !== null || e.data !== "pbmb-pointer" || !e.ports || e.ports.length !== 1) return;
          window.__pbNativePort = e.ports[0];
        });
      })();
    