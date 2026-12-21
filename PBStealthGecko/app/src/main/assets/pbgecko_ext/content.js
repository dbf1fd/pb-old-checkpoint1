"use strict";

// Isolated content script only signals the background worker; it adds no page globals/DOM.
try {
  browser.runtime.sendMessage({ type: "pb-gecko-page-ready" }).catch(() => {});
} catch (e) {}
