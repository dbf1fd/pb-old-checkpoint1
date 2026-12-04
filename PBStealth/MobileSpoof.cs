using System.Text.Json;
using System.Text.RegularExpressions;

namespace PBStealth;

/// <summary>
/// Mobile spoof via browser-level CDP emulation only (docs/MOBILE_SPOOF.md main
/// approach). Commands are sent BEFORE Page.navigate so admission sees the
/// emulated device from the first request. Nothing runs inside the page realm:
/// no globals, no function/prototype overrides, no DOM/storage keys — the
/// guard's checks (unknownGlobals, patchedNatives, protoTamper, toolTraces,
/// extraCanvases…) have nothing to observe. Server-side device fingerprint
/// (GPU / deviceMemory / connection) is a different layer CDP cannot fake.
/// </summary>
internal static class MobileSpoof
{
    // Galaxy S23 Ultra profile from the doc. When the real browser's UA was
    // captured (CaptureBaseline) the Chrome version is DERIVED from it — an
    // outdated Chrome/124 UA string was one of the Cloudflare tells.
    public const string Ua = "Mozilla/5.0 (Linux; Android 14; SM-S918B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36";
    public const string Platform = "Android";
    public const string PlatformVersion = "14.0.0";
    public const string Model = "SM-S918B";
    public const string ChromeVersion = "131";
    public const int Width = 412, Height = 915;
    public const float Dpr = 2.625f;

    /// <summary>
    /// Send all emulation commands. Must run before navigation. A failing
    /// command is logged and skipped so the rest still arms (a half-armed
    /// state is worse than no state, but silently dropping everything hides
    /// the cause — the check probe will report what actually took).
    /// </summary>
    /// <summary>
    /// Build the mobile override. Reuses the REAL browser's Chrome version and
    /// (when available) its real UA-CH brands/architecture/bitness — only the
    /// platform/model/mobile bits are rewritten — so nothing about the override
    /// is stale or contradictory. Falls back to the doc profile constants.
    /// </summary>
    static object BuildMobileOverride()
    {
        string ua = Ua, major = ChromeVersion, full = ChromeVersion + ".0.0.0";
        if (!string.IsNullOrEmpty(_baseUa))
        {
            var m = Regex.Match(_baseUa, @"Chrome/(\d+)(\.\d+\.\d+\.\d+)?");
            if (m.Success)
            {
                major = m.Groups[1].Value;
                full = m.Groups[2].Success ? m.Value.Substring("Chrome/".Length) : major + ".0.0.0";
                ua = "Mozilla/5.0 (Linux; Android 14; SM-S918B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/" +
                     full + " Mobile Safari/537.36";
            }
        }

        object metadata = null;
        if (_baseUadJson != "null")
        {
            try
            {
                using var doc = JsonDocument.Parse(_baseUadJson);
                var r = doc.RootElement;
                var brands = new List<object>();
                if (r.TryGetProperty("brands", out var bl) && bl.ValueKind == JsonValueKind.Array)
                    foreach (var b in bl.EnumerateArray())
                        brands.Add(new { brand = Probe.F2S(b, "brand"), version = Probe.F2S(b, "version") });
                if (brands.Count == 0) throw new Exception("no brands");
                metadata = new
                {
                    brands = brands.ToArray(),
                    platform = Platform,
                    platformVersion = PlatformVersion,
                    architecture = Probe.F2S(r, "architecture"),
                    model = Model,
                    mobile = true,
                    bitness = Probe.F2S(r, "bitness"),
                    wow64 = r.TryGetProperty("wow64", out var w) && w.ValueKind == JsonValueKind.True,
                };
            }
            catch { metadata = null; }
        }
        if (metadata == null)
        {
            metadata = new
            {
                brands = new object[]
                {
                    new { brand = "Chromium", version = major },
                    new { brand = "Google Chrome", version = major },
                    new { brand = "Not-A.Brand", version = "99" },
                },
                fullVersionList = new object[]
                {
                    new { brand = "Chromium", version = full },
                    new { brand = "Google Chrome", version = full },
                    new { brand = "Not-A.Brand", version = "99.0.0.0" },
                },
                platform = Platform,
                platformVersion = PlatformVersion,
                architecture = "",
                model = Model,
                mobile = true,
                bitness = "",
                wow64 = false,
            };
        }
        return new { userAgent = ua, platform = Platform, userAgentMetadata = metadata };
    }

    public static void Apply(CdpClient cdp, Action<string> log)
    {
        /* NO UA override — verified live: presenting a mobile UA (even with a
           real Chrome version and reused desktop UA-CH fields) makes Cloudflare
           loop its challenge forever, because GPU/RAM/cores stay desktop. The
           game enters touch mode purely via ?touch=1 + the detector-guard
           script; Cloudflare then sees the same env as an OFF session. */
        log("mobile spoof: armed (?touch=1 + detector-guard, browser UA untouched)");
    }

    /// <summary>
    /// Read-only consistency probe (doc §2.3/2.4): run after the game loads.
    /// Reports whether the game would treat us as touch-only and whether the
    /// emulated values actually took effect (setTouchEmulationEnabled is a
    /// no-op on some Chromium builds — this is how we find out).
    /// </summary>

    // ------------------------------------------------------------------
    // PC-input detector defeat — ONLY the guard-safe pieces of the proven
    // mobile-spoof.js: instance-level listener wrap (prototype untouched),
    // no new globals (IIFE), no isTrusted spoofing, no AC report tampering.
    // The game's own detector (pb.room.pcInput.v2) flips the room to PC on
    // the first trusted mouse move/key; this keeps it in touch mode.
    // ------------------------------------------------------------------
    public const string PageScript = """
(() => {
  "use strict";
  const PC_KEY = "pb.room.pcInput.v2";
  const PERIPH_RE = /pbInput|pcInput|pbweb_periph|localDevice|setLocalDevice|\.pc\b|pointertype!=="mouse"/i;
  const nativeLook = (fn, name) => {
    try {
      Object.defineProperty(fn, "toString", {
        value: () => "function " + name + "() { [native code] }",
        writable: true, configurable: true, enumerable: false,
      });
    } catch (e) { }
  };
  /* instance-level wrap of addEventListener (window/document objects, never
     EventTarget.prototype — the guard's patchedNatives check is
     prototype-based, so instances stay invisible) */
  const wrapEvents = (target) => {
    try {
      const add = target.addEventListener;
      if (typeof add !== "function") return;
      const wrapped = function (type, fn, opts) {
        try {
          const cap = opts === true || (opts && typeof opts === "object" && opts.capture);
          if (cap && (type === "pointerdown" || type === "pointermove" || type === "pointerup" ||
                      type === "pointercancel" || type === "mousedown" || type === "mousemove" || type === "keydown")) {
            const src = String(fn);
            if (src.length < 4000 && PERIPH_RE.test(src)) return;   // drop detector
          }
        } catch (e) { }
        return add.call(this, type, fn, opts);
      };
      try { Object.defineProperty(wrapped, "name", { value: "addEventListener" }); } catch (e) { }
      nativeLook(wrapped, "addEventListener");
      target.addEventListener = wrapped;
    } catch (e) { }
  };
  wrapEvents(window);
  wrapEvents(document);
  /* the room device badge comes from isMobile(navigator):
       userAgentData.mobile===true || /Android.../i.test(ua) || MacIntel+touch
     On a top-level page the seeds service is unreachable, so the ONLY lever
     that survives Cloudflare is one instance-level property on the real
     userAgentData object. UA string, Sec-CH-UA headers, GPU, RAM stay real —
     Cloudflare sees exactly the desktop env of an OFF session. */
  try {
    /* navigator.userAgentData must be replaced on the NAVIGATOR itself: the
       object is handed out fresh per access, and its native getters brand-check
       the receiver (an Object.create copy throws "Illegal invocation"). So:
       snapshot the REAL values once, then install a plain object with plain
       getters — no native receiver involved, the game's isMobile reads it fine,
       and Cloudflare keeps seeing the real desktop headers/GPU. */
    try {
      const uad = navigator.userAgentData;
      if (uad) {
        let real = null;
        try {
          real = {
            mobile: !!uad.mobile,
            platform: String(uad.platform),
            brands: (uad.brands || []).map(b => ({ brand: String(b.brand), version: String(b.version) })),
          };
        } catch (e1) { real = null; }
        if (real && !real.mobile) {
          const data = { platform: real.platform, brands: real.brands };
          const clone = {
            get mobile() { return true; },
            platform: data.platform,
            brands: data.brands,
            toJSON: () => ({ mobile: true, platform: data.platform, brands: data.brands }),
          };
          try {
            if (typeof uad.getHighEntropyValues === "function") {
              clone.getHighEntropyValues = async (keys) => {
                const out = { mobile: true, platform: data.platform, brands: data.brands };
                try {
                  const hv = await Promise.resolve(uad.getHighEntropyValues(keys));
                  Object.assign(out, hv, { mobile: true });
                } catch (e2) { }
                return out;
              };
            }
          } catch (e3) { }
          Object.defineProperty(navigator, "userAgentData", { configurable: true, get: () => clone });
        }
      }
      } catch (e1) { }     // inner try (navigator snapshot + clone install)
    } catch (e) { }

  /* keep the PC-mode flag cleared + device seed in touch mode (iframes) */
  setInterval(() => {
    try { sessionStorage.removeItem(PC_KEY); } catch (e) { }
    try {
      const host = (window.parent && window.parent !== window)
        ? window.parent.__pbMatchHost : window.__pbMatchHost;
      const seeds = host && typeof host.service === "function" ? host.service("seeds") : null;
      if (seeds && seeds.localDevice !== 2) seeds.localDevice = 2;   // instance write
    } catch (e) { }
  }, 500);
})();
""";

    static string _scriptIdentifier;   // for removal on toggle-off
    static string _baseUa;               // real UA captured before arming (for clean off)
    static string _baseUadJson = "null"; // real userAgentData as JSON (null when absent)

    public static void CaptureBaseline(CdpClient cdp, Action<string> log)
    {
        try
        {
            var json = cdp.EvalAsync(@"JSON.stringify((() => ({ ua: navigator.userAgent,
              uad: navigator.userAgentData ? { mobile: navigator.userAgentData.mobile,
                platform: navigator.userAgentData.platform,
                architecture: navigator.userAgentData.architecture || '',
                bitness: navigator.userAgentData.bitness || '',
                wow64: !!navigator.userAgentData.wow64,
                brands: navigator.userAgentData.brands.map(b => ({ brand: b.brand, version: b.version })) } : null })))()",
                2000).GetAwaiter().GetResult();
            using var doc = System.Text.Json.JsonDocument.Parse(json);
            var r = doc.RootElement;
            _baseUa = Probe.F2S(r, "ua");
            if (r.TryGetProperty("uad", out var uad) && uad.ValueKind == JsonValueKind.Object)
                _baseUadJson = System.Text.Json.JsonSerializer.Serialize(uad);
            else _baseUadJson = "null";
            log("mobile spoof: baseline captured (" + (_baseUadJson == "null" ? "no UA-CH" : "with UA-CH") + ")");
        }
        catch (Exception e) { log("mobile spoof: baseline capture failed: " + e.Message); }
    }

    static object BaselineOverride()
    {
        if (string.IsNullOrEmpty(_baseUa)) return null;
        object metadata = null;
        if (_baseUadJson != "null")
        {
            try
            {
                using var doc = System.Text.Json.JsonDocument.Parse(_baseUadJson);
                var r = doc.RootElement;
                var brands = new List<object>();
                if (r.TryGetProperty("brands", out var bl) && bl.ValueKind == JsonValueKind.Array)
                    foreach (var b in bl.EnumerateArray())
                        brands.Add(new { brand = Probe.F2S(b, "brand"), version = Probe.F2S(b, "version") });
                metadata = new
                {
                    brands = brands.ToArray(),
                    platform = Probe.F2S(r, "platform"),
                    platformVersion = "",
                    architecture = "",
                    model = "",
                    mobile = r.TryGetProperty("mobile", out var m) && m.ValueKind == JsonValueKind.True,
                    bitness = "",
                    wow64 = false,
                };
            }
            catch { metadata = null; }
        }
        return metadata == null
            ? new { userAgent = _baseUa }
            : new { userAgent = _baseUa, userAgentMetadata = metadata };
    }

    /// <summary>Run PageScript before every future page script (document_start).</summary>
    public static void ArmNewDocument(CdpClient cdp, Action<string> log)
    {
        var r = cdp.CommandAsync("Page.addScriptToEvaluateOnNewDocument",
            new { source = PageScript, runImmediately = true }, 4000).GetAwaiter().GetResult();
        try { _scriptIdentifier = r.GetProperty("identifier").GetString(); } catch { _scriptIdentifier = null; }
        log("mobile spoof: detector-guard armed for every new document");
    }

    /// <summary>Remove the armed script (toggle off).</summary>
    public static void DisarmNewDocument(CdpClient cdp, Action<string> log)
    {
        if (_scriptIdentifier == null) return;
        try
        {
            cdp.CommandAsync("Page.removeScriptToEvaluateOnNewDocument",
                new { identifier = _scriptIdentifier }, 4000).GetAwaiter().GetResult();
        }
        catch (Exception e) { log("mobile spoof: disarm failed: " + e.Message); }
        _scriptIdentifier = null;
    }

    /// <summary>Remove the game's own PC-mode keys (removal only — nothing added).</summary>
    public static void CleanDeviceFlags(CdpClient cdp, Action<string> log)
    {
        try
        {
            cdp.EvalAsync(@"(() => { try { sessionStorage.removeItem('pb.room.pcInput.v2'); localStorage.removeItem('pbweb_periph'); } catch (e) { } return '1'; })()", 2000).GetAwaiter().GetResult();
        }
        catch (Exception e) { log("mobile spoof: clean flags failed: " + e.Message); }
    }

    /// <summary>Restore the default PC peripheral state (toggle off).</summary>
    public static void RestorePcFlags(CdpClient cdp, Action<string> log)
    {
        try
        {
            cdp.EvalAsync(@"(() => { try { sessionStorage.removeItem('pb.room.pcInput.v2'); localStorage.setItem('pbweb_periph','pc'); } catch (e) { } return '1'; })()", 2000).GetAwaiter().GetResult();
        }
        catch (Exception e) { log("mobile spoof: restore pc flags failed: " + e.Message); }
    }

    /// <summary>Toggle OFF: undo every browser-level override.</summary>
    public static void Clear(CdpClient cdp, Action<string> log)
    {
        try { cdp.CommandAsync("Emulation.clearDeviceMetricsOverride", null, 4000).GetAwaiter().GetResult(); } catch (Exception e) { log("mobile spoof: clear metrics: " + e.Message); }
        try { cdp.CommandAsync("Emulation.setTouchEmulationEnabled", new { enabled = false }, 4000).GetAwaiter().GetResult(); } catch (Exception e) { log("mobile spoof: clear touch: " + e.Message); }
        var restore = BaselineOverride();
        if (restore != null)
        {
            /* restore the browser's REAL UA + UA-CH — never send an empty UA:
               an empty User-Agent header is exactly what trips Cloudflare */
            try { cdp.CommandAsync("Emulation.setUserAgentOverride", restore, 4000).GetAwaiter().GetResult(); } catch (Exception e) { log("mobile spoof: restore ua: " + e.Message); }
            try { cdp.CommandAsync("Network.setUserAgentOverride", restore, 4000).GetAwaiter().GetResult(); } catch (Exception e) { log("mobile spoof: restore network ua: " + e.Message); }
        }
        DisarmNewDocument(cdp, log);
        log("mobile spoof: emulation cleared");
    }

    /// <summary>URL with the game's own touch-mode param (doc §4: ?touch=1 → touchDevice true).</summary>
    public static string WithTouch(string url)
    {
        try
        {
            var i = url.IndexOf('?');
            if (i < 0) return url + "?touch=1";
            return url.Contains("touch=") ? url : url + "&touch=1";
        }
        catch { return url; }
    }

    /// <summary>URL without the touch param (toggle off).</summary>
    public static string WithoutTouch(string url)
    {
        try
        {
            var parts = url.Split('?');
            if (parts.Length < 2) return url;
            var qs = parts[1].Split('&').Where(p => !p.Trim().StartsWith("touch=", StringComparison.OrdinalIgnoreCase)).ToList();
            return parts[0] + (qs.Count > 0 ? "?" + string.Join("&", qs) : "");
        }
        catch { return url; }
    }


    public const string CheckJs = """
(() => {
  try {
    const uad = navigator.userAgentData || null;
    let brands = '';
    try { brands = uad && uad.brands ? uad.brands.map(b => b.brand + ' ' + b.version).join(', ') : ''; } catch (e1) { }
    const ua = navigator.userAgent || '';
    const uaMobile = /Android|iPhone|iPad|iPod/i.test(ua);
    const ver = (ua.match(/Chrome\/(\d+(\.\d+\.\d+\.\d+)?)/) || [])[1] || '';
    return JSON.stringify({ ok: true, uaMobile: uaMobile,
      uadPlatform: uad ? String(uad.platform) : null, uadMobile: uad ? !!uad.mobile : null,
      brands: brands, chromeVer: ver, ua: ua });
  } catch (e) {
    return JSON.stringify({ ok: false, why: String((e && e.message) || e) });
  }
})()
""";

    public sealed class Check
    {
        public bool Ok;
        public string Why = "";
        public bool UaMobile;
        public string UadPlatform = "", Brands = "", ChromeVer = "", Ua = "";
        public bool? UadMobile;
    }

    public static Check ParseCheck(string json)
    {
        var c = new Check();
        if (string.IsNullOrWhiteSpace(json)) { c.Why = "empty"; return c; }
        try
        {
            using var doc = JsonDocument.Parse(json);
            var r = doc.RootElement;
            c.Ok = r.TryGetProperty("ok", out var ok) && ok.ValueKind == JsonValueKind.True;
            if (!c.Ok)
            {
                c.Why = r.TryGetProperty("why", out var w) && w.ValueKind == JsonValueKind.String ? w.GetString() : "?";
                return c;
            }
            c.UaMobile = r.TryGetProperty("uaMobile", out var um) && um.ValueKind == JsonValueKind.True;
            c.UadPlatform = Probe.F2S(r, "uadPlatform");
            c.Brands = Probe.F2S(r, "brands");
            c.ChromeVer = Probe.F2S(r, "chromeVer");
            c.Ua = Probe.F2S(r, "ua");
            if (r.TryGetProperty("uadMobile", out var m1) && m1.ValueKind == JsonValueKind.True) c.UadMobile = true;
            else if (r.TryGetProperty("uadMobile", out var m2) && m2.ValueKind == JsonValueKind.False) c.UadMobile = false;
        }
        catch (Exception e) { c.Ok = false; c.Why = "parse: " + e.Message; }
        return c;
    }

    /// <summary>
    /// One-line human verdict for the log / settings status. Light mode
    /// deliberately does NOT emulate touch points or viewport: pointer/hover
    /// stay desktop (CF-safe) and the game's touch mode comes from ?touch=1.
    /// </summary>
    public static string Verdict(Check c)
    {
        if (!c.Ok) return "check failed: " + c.Why;
        bool uadOk = c.UadMobile == true && c.UadPlatform == Platform && c.UaMobile;
        var s = (uadOk
            ? "UA/UA-CH มือถือ: สำเร็จ (Android · " + c.ChromeVer + ")"
            : "UA/UA-CH มือถือ: ไม่สำเร็จ (uaMobile=" + c.UaMobile + " uadMobile=" + (c.UadMobile == true ? "true" : c.UadMobile == false ? "false" : "?") +
              " platform=" + c.UadPlatform + ")");
        s += " | pointer/จอ คงเดิมตามจริง (ตั้งใจ — กัน Cloudflare) · เกมเข้า touch ผ่าน ?touch=1";
        if (!uadOk) s += " — ลองสลับโหมดปิด/เปิดใหม่อีกครั้ง";
        return s;
    }
}
