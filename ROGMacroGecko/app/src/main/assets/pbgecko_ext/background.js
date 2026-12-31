"use strict";
/* Server rejects Gecko/Firefox UA as "unofficial app" (HTTP /api and WSS /tcp).
   Keep the real Gecko UA for documents/Cloudflare Turnstile, rewrite only the
   User-Agent request header sent to shootingpoint.xyz hosts (including wss). */
(function () {
  try {
    var CHROME_UA = "Mozilla/5.0 (Linux; Android 14; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/159.0.0.0 Mobile Safari/537.36";
    var isGameHost = function (u) {
      try {
        var h = new URL(String(u || "")).hostname.toLowerCase();
        return h === "shootingpoint.xyz" || h.endsWith(".shootingpoint.xyz");
      } catch (e) { return false; }
    };
    browser.webRequest.onBeforeSendHeaders.addListener(function (details) {
      if (!isGameHost(details.url)) return {};
      var h = details.requestHeaders || [];
      var found = false;
      for (var i = 0; i < h.length; i++) {
        if (String(h[i].name || "").toLowerCase() === "user-agent") { h[i].value = CHROME_UA; found = true; }
      }
      if (!found) h.push({ name: "User-Agent", value: CHROME_UA });
      return { requestHeaders: h };
    }, { urls: ["<all_urls>"] }, ["blocking", "requestHeaders"]);
  } catch (e) {}
})();
