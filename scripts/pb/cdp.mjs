// scripts/pb/cdp.mjs — minimal CDP client shared by the PB toolkit.
// Usage:
//   import { listPages, connect, evaluate, addNewDocumentScript } from "./cdp.mjs";
//   const pages = await listPages(9222);              // [{ id, title, url }]
//   const c = await connect("ws://127.0.0.1:9222/devtools/page/<id>");
//   const v = await c.evaluate("1+1");                 // -> "2"
//   const id = await c.addNewDocumentScript(src, true); // Page.enable + arm
//   c.close();                                         // closing removes armed scripts!
//
// GOTCHAS learned the hard way (see docs/TOOLKIT.md):
//   · Page.addScriptToEvaluateOnNewDocument is a silent no-op unless
//     Page.enable was sent on the SAME connection first.
//   · A script armed on a connection is REMOVED when that WebSocket closes —
//     keep the session open for as long as the script must live.
//   · Everything is target-scoped: one connection per tab.

const DEFAULT_PORT = 9222;

export async function listPages(port = DEFAULT_PORT, timeoutMs = 3000) {
  const ctrl = new AbortController();
  const t = setTimeout(() => ctrl.abort(), timeoutMs);
  try {
    const res = await fetch(`http://127.0.0.1:${port}/json`, { signal: ctrl.signal });
    const list = await res.json();
    return list.filter(p => p.type === "page")
      .map(p => ({ id: p.id, title: p.title, url: p.url, ws: p.webSocketDebuggerUrl }));
  } finally { clearTimeout(t); }
}

export function connect(wsUrl, { onPageEvent } = {}) {
  const ws = new WebSocket(wsUrl);
  let seq = 0;
  const pending = new Map();

  const ready = new Promise((resolve, reject) => {
    ws.onopen = () => resolve(api);
    ws.onerror = () => reject(new Error("cdp: websocket error"));
    setTimeout(() => reject(new Error("cdp: connect timeout")), 5000);
  });

  ws.onmessage = e => {
    const d = JSON.parse(e.data);
    if (d.id && pending.has(d.id)) {
      const { resolve, reject } = pending.get(d.id);
      pending.delete(d.id);
      d.error ? reject(new Error(d.error.message)) : resolve(d.result);
    } else if (d.method && onPageEvent) {
      onPageEvent(d.method, d.params);
    }
  };

  const send = (method, params = {}) => new Promise((resolve, reject) => {
    const id = ++seq;
    pending.set(id, { resolve, reject });
    ws.send(JSON.stringify({ id, method, params }));
    setTimeout(() => {
      if (pending.has(id)) { pending.delete(id); reject(new Error(`cdp: ${method} timeout`)); }
    }, 15000);
  });

  const api = {
    send,
    /** Evaluate an expression in the page main world, return the serialized value. */
    async evaluate(expression, { awaitPromise = true } = {}) {
      const r = await send("Runtime.evaluate", { expression, returnByValue: true, awaitPromise });
      if (r.exceptionDetails) throw new Error("page: " + (r.exceptionDetails.exception?.description || "uncaught"));
      return r.result?.value;
    },
    /** Enable the Page domain (REQUIRED before addNewDocumentScript) and arm a
        document-start script. Returns the identifier used for removal. */
    async addNewDocumentScript(source, runImmediately = true) {
      await send("Page.enable", {});
      const r = await send("Page.addScriptToEvaluateOnNewDocument", { source, runImmediately });
      return r.identifier;
    },
    async removeNewDocumentScript(identifier) {
      await send("Page.removeScriptToEvaluateOnNewDocument", { identifier });
    },
    async navigate(url) { await send("Page.navigate", { url }); },
    close() { try { ws.close(); } catch { } },
  };
  return ready;
}

/** Convenience: connect to every game page matching a URL filter. */
export async function connectAll(port, urlFilter = () => true) {
  const pages = await listPages(port);
  const conns = [];
  for (const p of pages) {
    if (!urlFilter(p.url)) continue;
    try { conns.push({ page: p, c: await connect(p.ws) }); } catch (e) { console.error(`connect ${p.id}: ${e.message}`); }
  }
  return conns;
}
