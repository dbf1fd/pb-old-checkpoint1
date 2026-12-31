import fs from 'node:fs';
import path from 'node:path';

const OUT_DIR = path.resolve('C:/Users/YoruDekD/Documents/PB-old-checkpoint1/dump-shootingpoint');
const CDP_HTTP = `http://127.0.0.1:${process.env.CDP_PORT || '9222'}`;

function ensureDir(dir) {
  fs.mkdirSync(dir, { recursive: true });
}

function sanitizeSegment(seg) {
  return seg.replace(/[<>:"/\\|?*\x00-\x1f]/g, '_').slice(0, 120) || '_';
}

function urlToRelPath(rawUrl, fallbackPrefix = 'misc') {
  try {
    const u = new URL(rawUrl);
    if (u.protocol === 'blob:' || u.protocol === 'data:' || u.protocol === 'javascript:') {
      return path.join(fallbackPrefix, sanitizeSegment(rawUrl.slice(0, 80)));
    }
    let pathname = decodeURIComponent(u.pathname || '/');
    if (pathname.endsWith('/')) pathname += 'index.html';
    const parts = pathname.split('/').filter(Boolean).map(sanitizeSegment);
    if (parts.length === 0) parts.push('index.html');
    return path.join(sanitizeSegment(u.host || 'unknown'), ...parts);
  } catch {
    return path.join(fallbackPrefix, sanitizeSegment(rawUrl));
  }
}

class CDPClient {
  constructor(wsUrl) {
    this.wsUrl = wsUrl;
    this.nextId = 1;
    this.pending = new Map();
    this.listeners = new Map();
  }

  async connect() {
    this.ws = new WebSocket(this.wsUrl);
    await new Promise((resolve, reject) => {
      this.ws.addEventListener('open', resolve, { once: true });
      this.ws.addEventListener('error', (e) => reject(new Error(`WS error: ${e.message || e}`)), { once: true });
    });
    this.ws.addEventListener('message', (ev) => {
      const msg = JSON.parse(ev.data.toString());
      if (msg.id && this.pending.has(msg.id)) {
        const { resolve, reject } = this.pending.get(msg.id);
        this.pending.delete(msg.id);
        if (msg.error) reject(new Error(`${msg.error.code}: ${msg.error.message}`));
        else resolve(msg.result);
      } else if (msg.method) {
        const arr = this.listeners.get(msg.method);
        if (arr) for (const fn of arr) fn(msg.params);
      }
    });
  }

  on(method, fn) {
    if (!this.listeners.has(method)) this.listeners.set(method, []);
    this.listeners.get(method).push(fn);
  }

  send(method, params = {}, timeoutMs = 5000) {
    const id = this.nextId++;
    return new Promise((resolve, reject) => {
      const timer = setTimeout(() => {
        if (this.pending.has(id)) {
          this.pending.delete(id);
          reject(new Error(`Timeout after ${timeoutMs}ms: ${method}`));
        }
      }, timeoutMs);
      this.pending.set(id, {
        resolve: (v) => { clearTimeout(timer); resolve(v); },
        reject: (e) => { clearTimeout(timer); reject(e); },
      });
      this.ws.send(JSON.stringify({ id, method, params }));
    });
  }

  close() {
    try { this.ws.close(); } catch {}
  }
}

async function dumpScriptsFromTarget(wsUrl, outSubdir, label) {
  const client = new CDPClient(wsUrl);
  const scripts = [];
  await client.connect();
  client.on('Debugger.scriptParsed', (params) => {
    scripts.push(params);
  });
  await client.send('Debugger.enable');
  await client.send('Debugger.setSkipAllPauses', { skip: true }).catch(() => {});
  client.on('Debugger.paused', () => { client.send('Debugger.resume').catch(() => {}); });
  await client.send('Debugger.resume').catch(() => {});
  await new Promise((r) => setTimeout(r, 1500));

  const dir = path.join(OUT_DIR, outSubdir);
  ensureDir(dir);
  const manifest = [];
  let saved = 0;

  for (const s of scripts) {
    if (s.url && (s.url.startsWith('chrome-extension://') || s.url.includes('challenges.cloudflare.com'))) {
      continue;
    }
    try {
      const { scriptSource } = await client.send('Debugger.getScriptSource', { scriptId: s.scriptId });
      if (!scriptSource) continue;
      let baseName;
      if (s.url) {
        try {
          const u = new URL(s.url);
          baseName = sanitizeSegment(path.basename(u.pathname) || u.host || 'script');
        } catch {
          baseName = sanitizeSegment(s.url);
        }
      } else {
        baseName = 'inline_or_eval';
      }
      if (!baseName.endsWith('.js') && !baseName.endsWith('.mjs')) baseName += '.js';
      const fileName = `${s.scriptId}_${baseName}`;
      const fullPath = path.join(dir, fileName);
      fs.writeFileSync(fullPath, scriptSource, 'utf8');
      saved++;
      manifest.push({
        scriptId: s.scriptId,
        url: s.url || '(inline/eval/blob)',
        file: path.relative(OUT_DIR, fullPath),
        bytes: Buffer.byteLength(scriptSource, 'utf8'),
        sourceMapURL: s.sourceMapURL || null,
        hash: s.hash || null,
      });
    } catch (err) {
      manifest.push({
        scriptId: s.scriptId,
        url: s.url || '(inline/eval/blob)',
        error: err.message,
      });
    }
  }

  fs.writeFileSync(path.join(dir, 'manifest.json'), JSON.stringify(manifest, null, 2), 'utf8');
  console.log(`[${label}] scripts parsed=${scripts.length}, saved=${saved}`);
  return { client, manifest, saved };
}

async function main() {
  ensureDir(OUT_DIR);
  const targets = await (await fetch(`${CDP_HTTP}/json/list`)).json();
  const pageTarget = targets.find((t) => t.type === 'page' && t.url && t.url.includes('shootingpoint.xyz'));
  if (!pageTarget) {
    throw new Error('No shootingpoint.xyz page target found on CDP 9222');
  }
  console.log(`Target page: ${pageTarget.title} (${pageTarget.url})`);

  // 1. Dump all V8 parsed scripts from main page
  const { client, manifest: pageScripts } = await dumpScriptsFromTarget(pageTarget.webSocketDebuggerUrl, 'scripts', 'page');

  // 2. Dump Page.getResourceTree
  await client.send('Page.enable');
  const { frameTree } = await client.send('Page.getResourceTree');
  const resDir = path.join(OUT_DIR, 'resources');
  ensureDir(resDir);

  const resourcesManifest = [];
  async function walkFrame(node) {
    const frameId = node.frame.id;
    const frameUrl = node.frame.url;
    if (frameUrl && !frameUrl.includes('challenges.cloudflare.com')) {
      for (const r of node.resources || []) {
        if (!r.url || r.url.startsWith('data:') || r.url.includes('challenges.cloudflare.com')) continue;
        try {
          const { content, base64Encoded } = await client.send('Page.getResourceContent', { frameId, url: r.url });
          const rel = urlToRelPath(r.url, 'misc');
          const dest = path.join(resDir, rel);
          ensureDir(path.dirname(dest));
          const buf = base64Encoded ? Buffer.from(content, 'base64') : Buffer.from(content, 'utf8');
          fs.writeFileSync(dest, buf);
          resourcesManifest.push({ url: r.url, type: r.type, mimeType: r.mimeType, file: path.relative(OUT_DIR, dest), bytes: buf.length });
        } catch (err) {
          resourcesManifest.push({ url: r.url, type: r.type, error: err.message });
        }
      }
    }
    for (const child of node.childFrames || []) {
      await walkFrame(child);
    }
  }
  await walkFrame(frameTree);
  fs.writeFileSync(path.join(resDir, 'manifest.json'), JSON.stringify(resourcesManifest, null, 2), 'utf8');
  console.log(`[page] resources saved=${resourcesManifest.filter((x) => !x.error).length}/${resourcesManifest.length}`);

  // 3. Collect performance resource entries (catches fetch/XHR/wasm/json/audio/etc.)
  await client.send('Runtime.enable');
  const perfRes = await client.send('Runtime.evaluate', {
    expression: `JSON.stringify(performance.getEntriesByType('resource').map(e => ({ name: e.name, initiatorType: e.initiatorType, size: e.transferSize })))`,
    returnByValue: true,
  });
  const perfEntries = JSON.parse(perfRes.result.value || '[]');
  fs.writeFileSync(path.join(OUT_DIR, 'network-resources.json'), JSON.stringify(perfEntries, null, 2), 'utf8');

  // 4. Dump outerHTML snapshot of current DOM
  const domRes = await client.send('Runtime.evaluate', {
    expression: `document.documentElement.outerHTML`,
    returnByValue: true,
  });
  if (domRes.result && domRes.result.value) {
    fs.writeFileSync(path.join(OUT_DIR, 'dom-snapshot.html'), domRes.result.value, 'utf8');
  }

  client.close();

  // 5. Dump any worker targets (non-extension, non-cloudflare)
  const workerTargets = targets.filter(
    (t) =>
      (t.type === 'worker' || t.type === 'service_worker') &&
      !(t.url || '').startsWith('chrome-extension://') &&
      !(t.url || '').includes('cloudflare')
  );
  const workersSummary = [];
  for (const wt of workerTargets) {
    if (!wt.webSocketDebuggerUrl) continue;
    try {
      const { client: wc, manifest: wm, saved } = await dumpScriptsFromTarget(
        wt.webSocketDebuggerUrl,
        path.join('workers', wt.id.slice(0, 12)),
        `worker:${wt.id.slice(0, 8)}`
      );
      wc.close();
      workersSummary.push({ id: wt.id, url: wt.url, saved, scripts: wm });
    } catch (err) {
      workersSummary.push({ id: wt.id, url: wt.url, error: err.message });
    }
  }

  // 6. Write top-level summary
  const summary = {
    dumpedAt: new Date().toISOString(),
    targetUrl: pageTarget.url,
    targetTitle: pageTarget.title,
    counts: {
      pageScripts: pageScripts.filter((x) => !x.error).length,
      pageResources: resourcesManifest.filter((x) => !x.error).length,
      networkEntries: perfEntries.length,
      workers: workersSummary.length,
    },
    sourceMapsFound: pageScripts.filter((x) => x.sourceMapURL).map((x) => ({ url: x.url, sourceMapURL: x.sourceMapURL })),
    largestScripts: pageScripts
      .filter((x) => x.bytes)
      .sort((a, b) => b.bytes - a.bytes)
      .slice(0, 20)
      .map((x) => ({ file: x.file, url: x.url, bytes: x.bytes })),
  };
  fs.writeFileSync(path.join(OUT_DIR, 'summary.json'), JSON.stringify(summary, null, 2), 'utf8');
  console.log('SUMMARY:', JSON.stringify(summary.counts));
  console.log('TOP SCRIPTS:', JSON.stringify(summary.largestScripts.slice(0, 10), null, 2));
  process.exit(0);
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
