(() => {
  try {
    if (/challenges\.cloudflare\.com|cdn-cgi\/challenge-platform/.test(String(location.href || ""))) return;
  } catch (e) {}
  try {
    const FAKE_UA = "Mozilla/5.0 (Linux; Android 14; SM-S918B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36";
    const def = (o, p, get) => { try { Object.defineProperty(o, p, { configurable: true, enumerable: false, get }); } catch (e) {} };
    const nav = navigator;
    if (!/Android/i.test(String(nav.userAgent || ""))) {
      def(nav, "userAgent", () => FAKE_UA);
      def(nav, "appVersion", () => FAKE_UA.replace(/^Mozilla\//, ""));
    }
    def(nav, "platform", () => "Linux armv8l");
    def(nav, "maxTouchPoints", () => 5);
    try { if (nav.userAgentData) { def(nav.userAgentData, "mobile", () => true); def(nav.userAgentData, "platform", () => "Android"); } } catch (e) {}

    const origMM = window.matchMedia ? window.matchMedia : null;
    const fakeMQL = (media, matches) => ({
      media, matches, onchange: null,
      addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {},
      dispatchEvent() { return false; }
    });
    if (origMM) {
      const pickMM = function (query) {
        const ql = String(query || "").toLowerCase();
        if (/any-pointer\s*:\s*fine|pointer\s*:\s*fine/.test(ql)) return false;
        if (/any-pointer\s*:\s*coarse|pointer\s*:\s*coarse/.test(ql)) return true;
        if (/any-hover\s*:\s*hover|hover\s*:\s*hover/.test(ql)) return false;
        if (/any-hover\s*:\s*none|hover\s*:\s*none/.test(ql)) return true;
        return null;
      };
      const fallbackMM = function (query) {
        const m = pickMM(query);
        return m === null ? origMM.call(window, query) : fakeMQL(query, m);
      };
      let mm = fallbackMM;
      try {
        if (typeof Proxy === "function") {
          mm = new Proxy(origMM, {
            apply(target, thisArg, args) {
              const q = args && args.length ? args[0] : "";
              const m = pickMM(q);
              return m === null ? Reflect.apply(target, thisArg || window, args) : fakeMQL(q, m);
            }
          });
        } else {
          try { Object.defineProperty(fallbackMM, "name", { value: "matchMedia", configurable: true }); } catch (e) {}
        }
      } catch (eP) { }
      try { window.matchMedia = mm; } catch (eM) {}
    }
    try { if (!("ontouchstart" in window)) Object.defineProperty(window, "ontouchstart", { value: null, configurable: true, enumerable: false }); } catch (e) {}
    try { sessionStorage.removeItem("pb.room.pcInput.v2"); } catch (e) {}
    try { sessionStorage.removeItem("pb.room.pcInput.v1"); } catch (e) {}
    try { localStorage.removeItem("pb.room.pcInput.v2"); } catch (e) {}

    // Use the game's desktop-control override independently of device identity.
    // The game owns pointer lock, menus, mouse look, and keyboard controls.
    try {
      const url = new URL(location.href);
      url.searchParams.set("touch", "0");
      history.replaceState(history.state, "", url.href);
    } catch (error) {}

    /* The room detector also checks key, code, and trusted mouse pointer events. */
    // Preserve native keyboard and mouse events: rewriting them also breaks game controls.
    // Keep mousemove/mousedown and movement/button values available to desktop
    // controls, while exposing a consistent touch pointer lifecycle.
    for (const type of ["pointerdown", "pointermove", "pointerup", "pointercancel"]) {
      window.addEventListener(type, function (e) {
        if (!e.isTrusted || e.pointerType !== "mouse") return;
        try { Object.defineProperty(e, "pointerType", { configurable: true, get: () => "touch" }); } catch (error) {}
      }, true);
    }
    // Keep key/code and all mouse data intact. Only the legacy IME marker is
    // changed; the room classifier excludes keyCode 229 from physical keys.
    window.addEventListener("keydown", function (e) {
      if (!e.isTrusted) return;
      try { Object.defineProperty(e, "keyCode", { configurable: true, get: () => 229 }); } catch (error) {}
    }, true);

  } catch (e) {}
})();
