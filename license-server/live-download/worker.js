var __defProp = Object.defineProperty;
var __name = (target, value) => __defProp(target, "name", { value, configurable: true });

// src/admin-ui.mjs
var ADMIN_HTML = `<!doctype html>
<html lang="th">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>PB-LICENSE // TERMINAL ADMIN</title>
  <link rel="preconnect" href="https://fonts.gstatic.com" crossorigin />
  <link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600;700&family=JetBrains+Mono:wght@400;500;600&display=swap" />
  <style>
    /* layout: fixed sidebar + fluid content on a cool-grey canvas; one indigo accent, flat cards with a soft shadow */
    :root {
      color-scheme: light;
      --bg:#f4f6fa; --surface:#ffffff; --surface-2:#f1f4f9; --inset:#f6f8fb;
      --text:#0f172a; --muted:#64748b; --faint:#94a3b8;
      --border:#e4e9f0; --border-hi:#cbd5e1;
      --accent:#4f46e5; --accent-weak:rgba(79,70,229,.09); --accent-ring:rgba(79,70,229,.22);
      --good:#15803d; --good-weak:rgba(21,128,61,.10);
      --warn:#b45309; --warn-weak:rgba(180,83,9,.12);
      --crit:#dc2626; --crit-weak:rgba(220,38,38,.10);
      --shadow:0 1px 2px rgba(15,23,42,.05), 0 6px 20px rgba(15,23,42,.06);
      --shadow-lg:0 12px 36px rgba(15,23,42,.14);
      --radius:12px; --radius-sm:8px;
      --sans:"Inter", system-ui, -apple-system, "Segoe UI", sans-serif;
      --mono:"JetBrains Mono", ui-monospace, "Cascadia Mono", Consolas, monospace;
    }
    @media (prefers-color-scheme: dark) {
      :root:not([data-theme="light"]) {
        color-scheme: dark;
        --bg:#0a0e16; --surface:#111826; --surface-2:#0d131f; --inset:#0b111b;
        --text:#e7ebf3; --muted:#8e9bb0; --faint:#64748b;
        --border:#1f2a3a; --border-hi:#2c3a4e;
        --accent:#818cf8; --accent-weak:rgba(129,140,248,.14); --accent-ring:rgba(129,140,248,.30);
        --good:#4ade80; --good-weak:rgba(74,222,128,.12);
        --warn:#fbbf24; --warn-weak:rgba(251,191,36,.14);
        --crit:#f87171; --crit-weak:rgba(248,113,113,.14);
        --shadow:0 1px 2px rgba(0,0,0,.4), 0 8px 26px rgba(0,0,0,.42);
        --shadow-lg:0 18px 44px rgba(0,0,0,.55);
      }
    }
    :root[data-theme="dark"] {
      color-scheme: dark;
      --bg:#0a0e16; --surface:#111826; --surface-2:#0d131f; --inset:#0b111b;
      --text:#e7ebf3; --muted:#8e9bb0; --faint:#64748b;
      --border:#1f2a3a; --border-hi:#2c3a4e;
      --accent:#818cf8; --accent-weak:rgba(129,140,248,.14); --accent-ring:rgba(129,140,248,.30);
      --good:#4ade80; --good-weak:rgba(74,222,128,.12);
      --warn:#fbbf24; --warn-weak:rgba(251,191,36,.14);
      --crit:#f87171; --crit-weak:rgba(248,113,113,.14);
      --shadow:0 1px 2px rgba(0,0,0,.4), 0 8px 26px rgba(0,0,0,.42);
      --shadow-lg:0 18px 44px rgba(0,0,0,.55);
    }

    * { box-sizing: border-box; }
    body {
      margin: 0; min-height: 100vh; background: var(--bg); color: var(--text);
      font-family: var(--sans); font-size: 14px; line-height: 1.5;
      -webkit-font-smoothing: antialiased;
    }
    .mono { font-family: var(--mono); font-variant-numeric: tabular-nums; }
    .hidden { display: none !important; }
    h1, h2, h3 { margin: 0; font-weight: 600; }
    a { color: var(--accent); }
    @keyframes spin { to { transform: rotate(360deg); } }
    @keyframes blink { 0%, 49% { opacity: 1; } 50%, 100% { opacity: 0; } }
    @keyframes softPulse { 0%,100% { opacity: 1; } 50% { opacity: .35; } }
    @media (prefers-reduced-motion: reduce) {
      *, *::before, *::after { animation: none !important; transition: none !important; }
    }

    /* Loading overlay */
    #loadingOverlay {
      position: fixed; inset: 0; z-index: 999;
      background: color-mix(in srgb, var(--bg) 82%, transparent); backdrop-filter: blur(5px);
      display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 14px;
    }
    .spinner {
      width: 38px; height: 38px; border-radius: 50%;
      border: 3px solid var(--border-hi); border-top-color: var(--accent);
      animation: spin .7s linear infinite;
    }
    .loading-text { color: var(--muted); font-size: 13px; }

    /* Toast */
    #toast {
      position: fixed; right: 22px; bottom: 22px; z-index: 950;
      background: var(--surface); border: 1px solid var(--border);
      border-left: 3px solid var(--good); color: var(--text);
      padding: 12px 16px; border-radius: var(--radius-sm); font-size: 13px;
      box-shadow: var(--shadow-lg);
      opacity: 0; pointer-events: none; transform: translateY(12px);
      transition: opacity .2s ease, transform .24s cubic-bezier(.22,1.2,.36,1);
    }
    #toast.show { opacity: 1; transform: translateY(0); }

    /* Login */
    #loginGate { min-height: 100vh; display: flex; align-items: center; justify-content: center; padding: 20px; }
    .login-box {
      width: 100%; max-width: 400px; background: var(--surface);
      border: 1px solid var(--border); border-radius: var(--radius); overflow: hidden;
      box-shadow: var(--shadow-lg);
    }
    .cursor-blink::after { content: "_"; margin-left: 2px; color: var(--accent); animation: blink 1.1s steps(1) infinite; }
    .term-bar {
      display: flex; align-items: center; justify-content: space-between; gap: 12px;
      padding: 12px 16px; background: var(--surface-2); border-bottom: 1px solid var(--border);
      font-size: 12px; color: var(--muted);
    }
    .dots { display: flex; gap: 6px; }
    .dot { width: 9px; height: 9px; border-radius: 50%; opacity: .9; }
    .dot.r { background: var(--crit); } .dot.y { background: var(--warn); } .dot.g { background: var(--good); }
    .login-body { padding: 24px; display: grid; gap: 14px; }
    .login-err { color: var(--crit); font-size: 12px; min-height: 16px; }

    /* Shell */
    #dashboard { display: flex; min-height: 100vh; }
    .sidebar {
      width: 240px; flex-shrink: 0; background: var(--surface); border-right: 1px solid var(--border);
      display: flex; flex-direction: column; padding: 18px 14px; gap: 18px;
      position: sticky; top: 0; height: 100vh;
    }
    .brand { display: flex; align-items: center; gap: 11px; padding: 6px 6px 14px; border-bottom: 1px solid var(--border); }
    .brand-icon {
      width: 36px; height: 36px; border-radius: 9px; background: var(--accent); color: #fff;
      display: grid; place-items: center; font-weight: 700; font-size: 15px;
    }
    .brand-name { font-size: 14px; font-weight: 700; letter-spacing: .2px; }
    .brand-sub { font-size: 11px; color: var(--muted); letter-spacing: .4px; }

    .nav-group { display: grid; gap: 3px; }
    .nav-label { font-size: 11px; color: var(--faint); text-transform: uppercase; letter-spacing: .7px; padding: 0 10px 6px; }
    .nav-item {
      display: flex; align-items: center; gap: 11px; width: 100%; text-align: left;
      background: transparent; border: none; color: var(--muted);
      padding: 10px 12px; border-radius: var(--radius-sm); font-size: 13.5px; font-weight: 500;
      font-family: var(--sans); cursor: pointer;
      transition: background .15s ease, color .15s ease;
    }
    .nav-item:hover { background: var(--surface-2); color: var(--text); }
    .nav-item.active { background: var(--accent-weak); color: var(--accent); font-weight: 600; }
    .nav-badge {
      margin-left: auto; font-size: 11px; padding: 1px 8px; border-radius: 999px;
      background: var(--surface-2); color: var(--muted);
    }
    .nav-item.active .nav-badge { background: var(--accent); color: #fff; }

    .sidebar-foot { margin-top: auto; display: grid; gap: 10px; padding-top: 14px; border-top: 1px solid var(--border); }
    .sys-pill {
      display: flex; align-items: center; gap: 8px; font-size: 11px; color: var(--muted);
      padding: 8px 10px; border-radius: var(--radius-sm); background: var(--surface-2); border: 1px solid var(--border);
    }
    .pulse { width: 7px; height: 7px; border-radius: 50%; background: var(--good); animation: softPulse 2s ease-in-out infinite; }

    /* Main */
    .main { flex: 1; min-width: 0; padding: 26px 30px; display: grid; gap: 18px; align-content: start; }
    .page-head { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: 12px; }
    .page-title { font-size: 21px; font-weight: 700; letter-spacing: -.01em; }
    .page-sub { font-size: 13px; color: var(--muted); margin-top: 4px; max-width: 60ch; }

    /* KPIs */
    .stats { display: grid; grid-template-columns: repeat(auto-fit, minmax(170px, 1fr)); gap: 13px; }
    .stat {
      background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius);
      padding: 16px 18px; box-shadow: var(--shadow);
      display: flex; flex-direction: column; gap: 7px;
    }
    .stat-label { font-size: 12px; color: var(--muted); font-weight: 500; }
    .stat-val { font-size: 27px; font-weight: 700; letter-spacing: -.02em; line-height: 1; }
    .stat.ok .stat-val { color: var(--good); }
    .stat.warn .stat-val { color: var(--warn); }
    .stat.danger .stat-val { color: var(--crit); }

    /* Cards */
    .card { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius); overflow: hidden; box-shadow: var(--shadow); }
    .card-body { padding: 18px; }
    .hint { color: var(--muted); font-size: 12.5px; margin: 0 0 14px; line-height: 1.55; }
    .hint code { font-family: var(--mono); background: var(--surface-2); padding: 1px 5px; border-radius: 4px; font-size: 12px; }
    .row { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; }

    /* Controls */
    input, select, button {
      background: var(--inset); color: var(--text); border: 1px solid var(--border-hi);
      border-radius: var(--radius-sm); padding: 9px 12px; font-size: 13px; font-family: var(--sans);
      transition: border-color .15s ease, box-shadow .15s ease, background .15s ease, color .15s ease;
    }
    input::placeholder { color: var(--faint); }
    input:focus, select:focus { outline: none; border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-ring); }
    button {
      background: var(--accent); border-color: var(--accent); color: #fff; cursor: pointer; font-weight: 600;
    }
    button:hover { filter: brightness(1.07); }
    button:active { transform: translateY(1px); }
    button:focus-visible { outline: 2px solid var(--accent); outline-offset: 2px; }
    button.sec { background: var(--surface); border-color: var(--border-hi); color: var(--text); }
    button.sec:hover { background: var(--surface-2); filter: none; border-color: var(--accent); color: var(--accent); }
    button.danger { background: var(--crit-weak); border-color: color-mix(in srgb, var(--crit) 50%, transparent); color: var(--crit); }
    button.danger:hover { background: var(--crit); color: #fff; filter: none; }
    button.sm { padding: 5px 10px; font-size: 11.5px; border-radius: 6px; }

    /* Tables */
    .table-wrap { overflow-x: auto; }
    table { width: 100%; border-collapse: collapse; font-size: 13px; }
    th, td { text-align: left; padding: 11px 12px; border-bottom: 1px solid var(--border); white-space: nowrap; }
    th { color: var(--faint); font-weight: 600; font-size: 11px; text-transform: uppercase; letter-spacing: .5px; background: var(--inset); }
    tbody tr:last-child td { border-bottom: none; }
    tbody tr:hover td { background: var(--surface-2); }
    .badge { padding: 3px 9px; border-radius: 999px; font-size: 11px; font-weight: 600; border: 1px solid var(--border-hi); color: var(--muted); }
    .badge.active { border-color: transparent; color: var(--good); background: var(--good-weak); }
    .badge.unused { border-color: transparent; color: var(--warn); background: var(--warn-weak); }
    .badge.revoked { border-color: transparent; color: var(--crit); background: var(--crit-weak); }
    .ban-reason { display: block; color: var(--crit); font-size: 11px; margin-top: 3px; white-space: normal; max-width: 220px; }
    .muted { color: var(--muted); font-size: 12px; }
    pre {
      background: var(--inset); border: 1px solid var(--border); color: var(--text);
      padding: 12px; border-radius: var(--radius-sm); overflow: auto; max-height: 200px; margin: 12px 0 0; font-size: 12.5px;
      font-family: var(--mono);
    }
    .grid-form { display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 13px; }
    .field { display: grid; gap: 6px; }
    .field label { font-size: 12px; color: var(--muted); font-weight: 500; }

    @media (max-width: 860px) {
      #dashboard { flex-direction: column; }
      .sidebar { width: 100%; height: auto; position: static; border-right: none; border-bottom: 1px solid var(--border); }
      .nav-group { grid-template-columns: repeat(auto-fit, minmax(150px, 1fr)); }
      .main { padding: 18px 16px; }
    }
  </style>
</head>
<body>
  <div id="loadingOverlay" class="hidden">
    <div class="spinner"></div>
    <div id="loadingText" class="loading-text mono">[SYSTEM] \u0E01\u0E33\u0E25\u0E31\u0E07\u0E15\u0E23\u0E27\u0E08\u0E2A\u0E2D\u0E1A\u0E2A\u0E34\u0E17\u0E18\u0E34\u0E4C...</div>
  </div>

  <div id="toast" class="mono"></div>

  <div id="loginGate">
    <div class="login-box">
      <div class="term-bar mono">
        <div class="dots"><span class="dot r"></span><span class="dot y"></span><span class="dot g"></span></div>
        <span>ssh://root@pb-license-server</span>
      </div>
      <form id="loginForm" class="login-body">
        <div class="mono cursor-blink" style="color:var(--green);font-size:13px;">root@pb-license:~# auth --admin-key</div>
        <p class="hint" style="margin:0;">\u0E01\u0E23\u0E2D\u0E01\u0E23\u0E2B\u0E31\u0E2A\u0E1C\u0E48\u0E32\u0E19\u0E41\u0E2D\u0E14\u0E21\u0E34\u0E19 (PB_ADMIN_KEY) \u0E40\u0E1E\u0E37\u0E48\u0E2D\u0E40\u0E02\u0E49\u0E32\u0E2A\u0E39\u0E48\u0E23\u0E30\u0E1A\u0E1A\u0E08\u0E31\u0E14\u0E01\u0E32\u0E23\u0E04\u0E35\u0E22\u0E4C\u0E41\u0E25\u0E30\u0E2D\u0E31\u0E1B\u0E40\u0E14\u0E15</p>
        <input id="adminKey" class="mono" type="password" placeholder="PB_ADMIN_KEY..." autocomplete="current-password" required />
        <button type="submit">\u0E40\u0E02\u0E49\u0E32\u0E2A\u0E39\u0E48\u0E23\u0E30\u0E1A\u0E1A\u0E08\u0E31\u0E14\u0E01\u0E32\u0E23</button>
        <div id="loginErr" class="login-err"></div>
      </form>
    </div>
  </div>

  <div id="dashboard" class="hidden">
    <aside class="sidebar">
      <div class="brand">
        <div class="brand-icon mono">&gt;_</div>
        <div>
          <div class="brand-name">PB LICENSE</div>
          <div class="brand-sub mono">CLOUDFLARE D1</div>
        </div>
      </div>

      <div class="nav-group">
        <div class="nav-label">\u0E40\u0E21\u0E19\u0E39\u0E2B\u0E25\u0E31\u0E01</div>
        <button id="tabKeys" class="nav-item active" onclick="switchTab('keys')">
          <span>\u{1F511}</span><span>\u0E08\u0E31\u0E14\u0E01\u0E32\u0E23\u0E04\u0E35\u0E22\u0E4C</span><span id="navKeyCnt" class="nav-badge mono">0</span>
        </button>
        <button id="tabReleases" class="nav-item" onclick="switchTab('releases')">
          <span>\u{1F4E6}</span><span>\u0E2D\u0E31\u0E1B\u0E40\u0E14\u0E15 (.exe)</span>
        </button>
        <button id="tabLogs" class="nav-item" onclick="switchTab('logs')">
          <span>\u{1F4DC}</span><span>\u0E1B\u0E23\u0E30\u0E27\u0E31\u0E15\u0E34 (Logs)</span>
        </button>
      </div>

      <div class="sidebar-foot">
        <div class="sys-pill mono"><span class="pulse"></span><span>ONLINE // WORKERS</span></div>
        <button id="btnLogout" class="danger" style="width:100%;">\u0E2D\u0E2D\u0E01\u0E08\u0E32\u0E01\u0E23\u0E30\u0E1A\u0E1A</button>
      </div>
    </aside>

    <main class="main">
      <div class="page-head">
        <div>
          <h1 id="pageTitle" class="page-title">\u0E08\u0E31\u0E14\u0E01\u0E32\u0E23\u0E04\u0E35\u0E22\u0E4C\u0E44\u0E25\u0E40\u0E0B\u0E19\u0E2A\u0E4C</h1>
          <div id="pageSub" class="page-sub">\u0E2A\u0E23\u0E49\u0E32\u0E07\u0E04\u0E35\u0E22\u0E4C\u0E23\u0E32\u0E22\u0E0A\u0E31\u0E48\u0E27\u0E42\u0E21\u0E07/\u0E23\u0E32\u0E22\u0E27\u0E31\u0E19, \u0E41\u0E01\u0E49\u0E2B\u0E21\u0E32\u0E22\u0E40\u0E2B\u0E15\u0E38, \u0E23\u0E35\u0E40\u0E0B\u0E47\u0E15\u0E40\u0E04\u0E23\u0E37\u0E48\u0E2D\u0E07, \u0E15\u0E48\u0E2D\u0E40\u0E27\u0E25\u0E32 \u0E41\u0E25\u0E30\u0E41\u0E1A\u0E19/\u0E1B\u0E25\u0E14\u0E41\u0E1A\u0E19</div>
        </div>
        <button id="btnRefreshAll" class="sec">\u21BB \u0E23\u0E35\u0E40\u0E1F\u0E23\u0E0A\u0E02\u0E49\u0E2D\u0E21\u0E39\u0E25</button>
      </div>

      <div class="stats">
        <div class="stat"><div class="stat-label">\u0E04\u0E35\u0E22\u0E4C\u0E17\u0E31\u0E49\u0E07\u0E2B\u0E21\u0E14</div><div id="stTotal" class="stat-val mono">0</div></div>
        <div class="stat ok"><div class="stat-label">\u0E01\u0E33\u0E25\u0E31\u0E07\u0E43\u0E0A\u0E49\u0E07\u0E32\u0E19 (Active)</div><div id="stActive" class="stat-val mono">0</div></div>
        <div class="stat warn"><div class="stat-label">\u0E22\u0E31\u0E07\u0E44\u0E21\u0E48\u0E16\u0E39\u0E01\u0E43\u0E0A\u0E49 (Unused)</div><div id="stUnused" class="stat-val mono">0</div></div>
        <div class="stat danger"><div class="stat-label">\u0E16\u0E39\u0E01\u0E41\u0E1A\u0E19 (Revoked)</div><div id="stRevoked" class="stat-val mono">0</div></div>
      </div>

      <!-- TAB 1: KEYS -->
      <div id="viewKeys" style="display:grid;gap:16px;">
        <div class="card">
          <div class="term-bar mono"><span>$ keygen --create</span><span>\u0E2A\u0E23\u0E49\u0E32\u0E07\u0E04\u0E35\u0E22\u0E4C\u0E43\u0E2B\u0E21\u0E48 (\u0E23\u0E32\u0E22\u0E0A\u0E31\u0E48\u0E27\u0E42\u0E21\u0E07 / \u0E23\u0E32\u0E22\u0E27\u0E31\u0E19 / \u0E01\u0E33\u0E2B\u0E19\u0E14\u0E40\u0E2D\u0E07)</span></div>
          <div class="card-body">
            <p class="hint">\u0E40\u0E25\u0E37\u0E2D\u0E01\u0E41\u0E1E\u0E47\u0E01\u0E40\u0E01\u0E08\u0E41\u0E25\u0E30\u0E08\u0E33\u0E19\u0E27\u0E19 \u2014 \u0E2A\u0E32\u0E21\u0E32\u0E23\u0E16\u0E1E\u0E34\u0E21\u0E1E\u0E4C\u0E04\u0E35\u0E22\u0E4C\u0E17\u0E35\u0E48\u0E15\u0E49\u0E2D\u0E07\u0E01\u0E32\u0E23\u0E40\u0E2D\u0E07\u0E44\u0E14\u0E49 (\u0E23\u0E30\u0E1A\u0E1A\u0E40\u0E0A\u0E47\u0E01\u0E2B\u0E49\u0E32\u0E21\u0E0B\u0E49\u0E33\u0E43\u0E2B\u0E49\u0E2D\u0E31\u0E15\u0E42\u0E19\u0E21\u0E31\u0E15\u0E34)</p>
            <div class="row">
              <select id="plan">
                <option value="1h">1 \u0E0A\u0E31\u0E48\u0E27\u0E42\u0E21\u0E07 (1h)</option>
                <option value="3h">3 \u0E0A\u0E31\u0E48\u0E27\u0E42\u0E21\u0E07 (3h)</option>
                <option value="6h">6 \u0E0A\u0E31\u0E48\u0E27\u0E42\u0E21\u0E07 (6h)</option>
                <option value="12h">12 \u0E0A\u0E31\u0E48\u0E27\u0E42\u0E21\u0E07 (12h)</option>
                <option value="1d">1 \u0E27\u0E31\u0E19 (1d)</option>
                <option value="7d" selected>7 \u0E27\u0E31\u0E19 (7d)</option>
                <option value="30d">30 \u0E27\u0E31\u0E19 (30d)</option>
                <option value="lifetime">\u0E16\u0E32\u0E27\u0E23 (Lifetime)</option>
              </select>
              <select id="game" title="game">
                <option value="shootingpoint" selected>ShootingPoint</option>
                <option value="sfgo">Special Force GO (SFGO)</option>
              </select>
              <input id="count" type="number" min="1" max="500" value="1" style="width:82px" title="\u0E08\u0E33\u0E19\u0E27\u0E19\u0E04\u0E35\u0E22\u0E4C" />
              <input id="customKey" class="mono" placeholder="\u0E04\u0E35\u0E22\u0E4C\u0E01\u0E33\u0E2B\u0E19\u0E14\u0E40\u0E2D\u0E07 \u0E40\u0E0A\u0E48\u0E19 VIP-2026 (\u0E40\u0E27\u0E49\u0E19\u0E27\u0E48\u0E32\u0E07 = \u0E2A\u0E38\u0E48\u0E21)" style="width:240px" />
              <input id="note" placeholder="\u0E2B\u0E21\u0E32\u0E22\u0E40\u0E2B\u0E15\u0E38 \u0E40\u0E0A\u0E48\u0E19 \u0E0A\u0E37\u0E48\u0E2D\u0E25\u0E39\u0E01\u0E04\u0E49\u0E32" style="width:210px" />
              <button id="btnGen">+ \u0E2A\u0E23\u0E49\u0E32\u0E07\u0E04\u0E35\u0E22\u0E4C</button>
              <button id="btnCopyGen" class="sec">\u0E04\u0E31\u0E14\u0E25\u0E2D\u0E01\u0E17\u0E31\u0E49\u0E07\u0E2B\u0E21\u0E14</button>
            </div>
            <pre id="genOut" class="mono" style="display:none;"></pre>
          </div>
        </div>

        <div class="card">
          <div class="term-bar">
            <span class="mono">$ keys --list</span>
            <div class="row">
              <select id="statusFilter">
                <option value="all">\u0E17\u0E38\u0E01\u0E2A\u0E16\u0E32\u0E19\u0E30</option>
                <option value="active">\u0E01\u0E33\u0E25\u0E31\u0E07\u0E43\u0E0A\u0E49\u0E07\u0E32\u0E19</option>
                <option value="unused">\u0E22\u0E31\u0E07\u0E44\u0E21\u0E48\u0E16\u0E39\u0E01\u0E43\u0E0A\u0E49</option>
                <option value="revoked">\u0E16\u0E39\u0E01\u0E41\u0E1A\u0E19</option>
              </select>
              <input id="search" placeholder="\u0E04\u0E49\u0E19\u0E2B\u0E32\u0E04\u0E35\u0E22\u0E4C / \u0E42\u0E19\u0E49\u0E15 / HWID" style="width:210px" />
            </div>
          </div>
          <div class="card-body">
            <div class="table-wrap">
              <table>
                <thead>
                  <tr><th>\u0E04\u0E35\u0E22\u0E4C</th><th>\u0E41\u0E1E\u0E47\u0E01\u0E40\u0E01\u0E08</th><th>\u0E2A\u0E16\u0E32\u0E19\u0E30 / \u0E2A\u0E32\u0E40\u0E2B\u0E15\u0E38\u0E41\u0E1A\u0E19</th><th>\u0E23\u0E2B\u0E31\u0E2A\u0E40\u0E04\u0E23\u0E37\u0E48\u0E2D\u0E07 (HWID)</th><th>\u0E2B\u0E21\u0E14\u0E2D\u0E32\u0E22\u0E38</th><th>\u0E2B\u0E21\u0E32\u0E22\u0E40\u0E2B\u0E15\u0E38</th><th>\u0E08\u0E31\u0E14\u0E01\u0E32\u0E23</th></tr>
                </thead>
                <tbody id="keysBody"></tbody>
              </table>
            </div>
          </div>
        </div>
      </div>

      <!-- TAB 2: RELEASES -->
      <div id="viewReleases" class="hidden" style="display:grid;gap:16px;">
        <div class="card">
          <div class="term-bar mono"><span>$ release --publish</span><span>\u0E15\u0E31\u0E49\u0E07\u0E04\u0E48\u0E32\u0E40\u0E27\u0E2D\u0E23\u0E4C\u0E0A\u0E31\u0E19\u0E2D\u0E31\u0E1B\u0E40\u0E14\u0E15 (pb-native.exe)</span></div>
          <div class="card-body">
            <p class="hint">\u0E01\u0E23\u0E2D\u0E01\u0E40\u0E25\u0E02\u0E40\u0E27\u0E2D\u0E23\u0E4C\u0E0A\u0E31\u0E19\u0E43\u0E2B\u0E21\u0E48\u0E17\u0E35\u0E48\u0E15\u0E49\u0E2D\u0E07\u0E01\u0E32\u0E23\u0E1B\u0E25\u0E48\u0E2D\u0E22 (\u0E40\u0E27\u0E49\u0E19\u0E0A\u0E48\u0E2D\u0E07\u0E25\u0E34\u0E07\u0E01\u0E4C\u0E14\u0E32\u0E27\u0E19\u0E4C\u0E42\u0E2B\u0E25\u0E14\u0E27\u0E48\u0E32\u0E07\u0E44\u0E27\u0E49\u0E40\u0E1E\u0E37\u0E48\u0E2D\u0E43\u0E2B\u0E49\u0E23\u0E30\u0E1A\u0E1A\u0E43\u0E0A\u0E49 Worker Proxy \u0E2D\u0E31\u0E15\u0E42\u0E19\u0E21\u0E31\u0E15\u0E34)</p>
            <div class="grid-form">
              <div class="field"><label>\u0E40\u0E25\u0E02\u0E40\u0E27\u0E2D\u0E23\u0E4C\u0E0A\u0E31\u0E19\u0E43\u0E2B\u0E21\u0E48 (\u0E40\u0E0A\u0E48\u0E19 0.4.7)</label><input id="relVer" class="mono" placeholder="0.4.7" /></div>
              <div class="field"><label>\u0E04\u0E48\u0E32 SHA-256 (\u0E44\u0E21\u0E48\u0E1A\u0E31\u0E07\u0E04\u0E31\u0E1A)</label><input id="relSha" class="mono" placeholder="\u0E41\u0E2E\u0E0A SHA-256" /></div>
              <div class="field"><label>\u0E25\u0E34\u0E07\u0E01\u0E4C\u0E14\u0E32\u0E27\u0E19\u0E4C\u0E42\u0E2B\u0E25\u0E14 .exe (\u0E40\u0E27\u0E49\u0E19\u0E27\u0E48\u0E32\u0E07\u0E44\u0E14\u0E49)</label><input id="relUrl" placeholder="\u0E40\u0E27\u0E49\u0E19\u0E27\u0E48\u0E32\u0E07 = \u0E43\u0E0A\u0E49 Worker Proxy" /></div>
              <div class="field"><label>\u0E23\u0E32\u0E22\u0E25\u0E30\u0E40\u0E2D\u0E35\u0E22\u0E14\u0E01\u0E32\u0E23\u0E2D\u0E31\u0E1B\u0E40\u0E14\u0E15</label><input id="relNotes" placeholder="\u0E40\u0E0A\u0E48\u0E19 \u0E41\u0E01\u0E49\u0E1A\u0E31\u0E4A\u0E01 ESP" /></div>
            </div>
            <div class="row" style="margin-top:14px;">
              <label class="row" style="font-size:13px;cursor:pointer;">
                <input id="relForce" type="checkbox" style="width:auto;" /> \u0E1A\u0E31\u0E07\u0E04\u0E31\u0E1A\u0E25\u0E39\u0E01\u0E04\u0E49\u0E32\u0E2D\u0E31\u0E1B\u0E40\u0E14\u0E15\u0E17\u0E31\u0E19\u0E17\u0E35 (Force Update)
              </label>
              <button id="btnRelease">\u0E1A\u0E31\u0E19\u0E17\u0E36\u0E01\u0E40\u0E27\u0E2D\u0E23\u0E4C\u0E0A\u0E31\u0E19\u0E43\u0E2B\u0E21\u0E48</button>
              <span id="relMsg" class="muted mono"></span>
            </div>
          </div>
        </div>

        <div class="card">
          <div class="term-bar mono"><span>$ release --history</span><span>\u0E1B\u0E23\u0E30\u0E27\u0E31\u0E15\u0E34\u0E40\u0E27\u0E2D\u0E23\u0E4C\u0E0A\u0E31\u0E19\u0E17\u0E31\u0E49\u0E07\u0E2B\u0E21\u0E14</span></div>
          <div class="card-body">
            <div class="table-wrap">
              <table>
                <thead>
                  <tr><th>\u0E40\u0E27\u0E2D\u0E23\u0E4C\u0E0A\u0E31\u0E19</th><th>\u0E1A\u0E31\u0E07\u0E04\u0E31\u0E1A\u0E2D\u0E31\u0E1B\u0E40\u0E14\u0E15</th><th>SHA-256</th><th>\u0E25\u0E34\u0E07\u0E01\u0E4C\u0E14\u0E32\u0E27\u0E19\u0E4C\u0E42\u0E2B\u0E25\u0E14</th><th>\u0E23\u0E32\u0E22\u0E25\u0E30\u0E40\u0E2D\u0E35\u0E22\u0E14</th><th>\u0E40\u0E27\u0E25\u0E32\u0E17\u0E35\u0E48\u0E1A\u0E31\u0E19\u0E17\u0E36\u0E01</th></tr>
                </thead>
                <tbody id="releasesBody"></tbody>
              </table>
            </div>
          </div>
        </div>
      </div>

      <!-- TAB 3: LOGS -->
      <div id="viewLogs" class="hidden" style="display:grid;gap:16px;">
        <div class="card">
          <div class="term-bar mono"><span>$ trace --watermark</span><span>\u{1F50D} \u0E41\u0E01\u0E30\u0E23\u0E2D\u0E22\u0E44\u0E1F\u0E25\u0E4C\u0E2B\u0E25\u0E38\u0E14 (Leak Tracer)</span></div>
          <div class="card-body">
            <p class="hint">\u0E27\u0E32\u0E07\u0E23\u0E2B\u0E31\u0E2A\u0E25\u0E32\u0E22\u0E19\u0E49\u0E33 16 \u0E15\u0E31\u0E27\u0E2D\u0E31\u0E01\u0E29\u0E23 \u0E2B\u0E23\u0E37\u0E2D\u0E27\u0E32\u0E07\u0E02\u0E49\u0E2D\u0E04\u0E27\u0E32\u0E21\u0E08\u0E32\u0E01\u0E44\u0E1F\u0E25\u0E4C\u0E2A\u0E04\u0E23\u0E34\u0E1B\u0E15\u0E4C\u0E17\u0E35\u0E48\u0E2B\u0E25\u0E38\u0E14 (\u0E23\u0E30\u0E1A\u0E1A\u0E08\u0E30\u0E14\u0E36\u0E07 <code>pb-wm:...</code> / <code>__pb_wm</code> \u0E43\u0E2B\u0E49\u0E40\u0E2D\u0E07) \u0E40\u0E1E\u0E37\u0E48\u0E2D\u0E15\u0E32\u0E21\u0E2B\u0E32\u0E04\u0E35\u0E22\u0E4C, \u0E40\u0E04\u0E23\u0E37\u0E48\u0E2D\u0E07 (HWID) \u0E41\u0E25\u0E30 IP \u0E02\u0E2D\u0E07\u0E04\u0E19\u0E1B\u0E25\u0E48\u0E2D\u0E22\u0E44\u0E1F\u0E25\u0E4C</p>
            <div class="row">
              <input id="traceInput" class="mono" style="flex:1;min-width:240px;" placeholder="\u0E27\u0E32\u0E07\u0E23\u0E2B\u0E31\u0E2A\u0E25\u0E32\u0E22\u0E19\u0E49\u0E33 16 \u0E15\u0E31\u0E27 \u0E2B\u0E23\u0E37\u0E2D\u0E27\u0E32\u0E07\u0E42\u0E04\u0E49\u0E14\u0E17\u0E35\u0E48\u0E2B\u0E25\u0E38\u0E14..." />
              <button id="btnTrace" type="button">\u{1F50D} \u0E04\u0E49\u0E19\u0E2B\u0E32\u0E40\u0E08\u0E49\u0E32\u0E02\u0E2D\u0E07\u0E44\u0E1F\u0E25\u0E4C</button>
            </div>
            <div id="traceResult" class="muted" style="margin-top:12px;"></div>
          </div>
        </div>
        <div class="card">
          <div class="term-bar mono"><span>$ tail -n 50 audit.log</span><span>\u0E1B\u0E23\u0E30\u0E27\u0E31\u0E15\u0E34\u0E01\u0E32\u0E23\u0E43\u0E0A\u0E49\u0E07\u0E32\u0E19 50 \u0E23\u0E32\u0E22\u0E01\u0E32\u0E23\u0E25\u0E48\u0E32\u0E2A\u0E38\u0E14</span></div>
          <div class="card-body">
            <div class="table-wrap">
              <table>
                <thead>
                  <tr><th>\u0E40\u0E27\u0E25\u0E32</th><th>\u0E40\u0E2B\u0E15\u0E38\u0E01\u0E32\u0E23\u0E13\u0E4C</th><th>\u0E04\u0E35\u0E22\u0E4C</th><th>\u0E23\u0E2B\u0E31\u0E2A\u0E40\u0E04\u0E23\u0E37\u0E48\u0E2D\u0E07 (HWID)</th><th>IP</th><th>\u0E23\u0E32\u0E22\u0E25\u0E30\u0E40\u0E2D\u0E35\u0E22\u0E14</th></tr>
                </thead>
                <tbody id="logsBody"></tbody>
              </table>
            </div>
          </div>
        </div>
      </div>
    </main>
  </div>

  <script>
    const $ = (id) => document.getElementById(id);
    let activeKey = '';
    let allKeys = [];
    let toastTimer = null;

    const STATUS_TH = { active: '\u0E43\u0E0A\u0E49\u0E07\u0E32\u0E19\u0E2D\u0E22\u0E39\u0E48', unused: '\u0E22\u0E31\u0E07\u0E44\u0E21\u0E48\u0E43\u0E0A\u0E49', revoked: '\u0E16\u0E39\u0E01\u0E41\u0E1A\u0E19' };
    const ACTION_TH = {
      admin_generate: '\u0E41\u0E2D\u0E14\u0E21\u0E34\u0E19\u0E2A\u0E23\u0E49\u0E32\u0E07\u0E04\u0E35\u0E22\u0E4C',
      admin_revoke: '\u0E41\u0E2D\u0E14\u0E21\u0E34\u0E19\u0E41\u0E1A\u0E19\u0E04\u0E35\u0E22\u0E4C',
      admin_unban: '\u0E41\u0E2D\u0E14\u0E21\u0E34\u0E19\u0E1B\u0E25\u0E14\u0E41\u0E1A\u0E19\u0E04\u0E35\u0E22\u0E4C',
      admin_reset_hwid: '\u0E41\u0E2D\u0E14\u0E21\u0E34\u0E19\u0E23\u0E35\u0E40\u0E0B\u0E47\u0E15\u0E40\u0E04\u0E23\u0E37\u0E48\u0E2D\u0E07',
      self_reset_hwid: '\ud83d\udd04 \u0e1c\u0e39\u0e49\u0e43\u0e0a\u0e49\u0e23\u0e35\u0e40\u0e0b\u0e47\u0e15\u0e40\u0e04\u0e23\u0e37\u0e48\u0e2d\u0e07\u0e40\u0e2d\u0e07 (Discord)',
      admin_extend: '\u0E41\u0E2D\u0E14\u0E21\u0E34\u0E19\u0E15\u0E48\u0E2D\u0E2D\u0E32\u0E22\u0E38\u0E04\u0E35\u0E22\u0E4C',
      admin_note: '\u0E41\u0E2D\u0E14\u0E21\u0E34\u0E19\u0E41\u0E01\u0E49\u0E2B\u0E21\u0E32\u0E22\u0E40\u0E2B\u0E15\u0E38',
      activate_first: '\u0E40\u0E1B\u0E34\u0E14\u0E43\u0E0A\u0E49\u0E07\u0E32\u0E19\u0E04\u0E23\u0E31\u0E49\u0E07\u0E41\u0E23\u0E01',
      activate_ok: '\u0E25\u0E47\u0E2D\u0E01\u0E2D\u0E34\u0E19\u0E2A\u0E33\u0E40\u0E23\u0E47\u0E08',
      activate_rebind: '\u0E1C\u0E39\u0E01\u0E40\u0E04\u0E23\u0E37\u0E48\u0E2D\u0E07\u0E43\u0E2B\u0E21\u0E48\u0E2A\u0E33\u0E40\u0E23\u0E47\u0E08',
      activate_fail: '\u0E25\u0E47\u0E2D\u0E01\u0E2D\u0E34\u0E19\u0E44\u0E21\u0E48\u0E1C\u0E48\u0E32\u0E19',
      heartbeat_expired: '\u0E04\u0E35\u0E22\u0E4C\u0E2B\u0E21\u0E14\u0E2D\u0E32\u0E22\u0E38\u0E23\u0E30\u0E2B\u0E27\u0E48\u0E32\u0E07\u0E43\u0E0A\u0E49\u0E07\u0E32\u0E19',
      watermark_issued: '\u0E2D\u0E2D\u0E01\u0E25\u0E32\u0E22\u0E19\u0E49\u0E33\u0E44\u0E1F\u0E25\u0E4C',
      tamper_detected: '\u26A0 \u0E15\u0E23\u0E27\u0E08\u0E1E\u0E1A\u0E01\u0E32\u0E23\u0E41\u0E07\u0E30/\u0E14\u0E35\u0E1A\u0E31\u0E01',
      auto_ban: '\u0E23\u0E30\u0E1A\u0E1A\u0E41\u0E1A\u0E19\u0E2D\u0E31\u0E15\u0E42\u0E19\u0E21\u0E31\u0E15\u0E34',
    };
    const TAB_META = {
      keys: ['\u0E08\u0E31\u0E14\u0E01\u0E32\u0E23\u0E04\u0E35\u0E22\u0E4C\u0E44\u0E25\u0E40\u0E0B\u0E19\u0E2A\u0E4C', '\u0E2A\u0E23\u0E49\u0E32\u0E07\u0E04\u0E35\u0E22\u0E4C\u0E23\u0E32\u0E22\u0E0A\u0E31\u0E48\u0E27\u0E42\u0E21\u0E07/\u0E23\u0E32\u0E22\u0E27\u0E31\u0E19, \u0E41\u0E01\u0E49\u0E2B\u0E21\u0E32\u0E22\u0E40\u0E2B\u0E15\u0E38, \u0E23\u0E35\u0E40\u0E0B\u0E47\u0E15\u0E40\u0E04\u0E23\u0E37\u0E48\u0E2D\u0E07, \u0E15\u0E48\u0E2D\u0E40\u0E27\u0E25\u0E32 \u0E41\u0E25\u0E30\u0E41\u0E1A\u0E19/\u0E1B\u0E25\u0E14\u0E41\u0E1A\u0E19'],
      releases: ['\u0E2D\u0E31\u0E1B\u0E40\u0E14\u0E15\u0E40\u0E27\u0E2D\u0E23\u0E4C\u0E0A\u0E31\u0E19 (pb-native.exe)', '\u0E1B\u0E25\u0E48\u0E2D\u0E22\u0E40\u0E27\u0E2D\u0E23\u0E4C\u0E0A\u0E31\u0E19\u0E43\u0E2B\u0E21\u0E48\u0E43\u0E2B\u0E49\u0E42\u0E1B\u0E23\u0E41\u0E01\u0E23\u0E21\u0E1D\u0E31\u0E48\u0E07\u0E25\u0E39\u0E01\u0E04\u0E49\u0E32\u0E2D\u0E31\u0E1B\u0E40\u0E14\u0E15\u0E2D\u0E31\u0E15\u0E42\u0E19\u0E21\u0E31\u0E15\u0E34\u0E1E\u0E23\u0E49\u0E2D\u0E21\u0E14\u0E39\u0E1B\u0E23\u0E30\u0E27\u0E31\u0E15\u0E34\u0E22\u0E49\u0E2D\u0E19\u0E2B\u0E25\u0E31\u0E07'],
      logs: ['\u0E1B\u0E23\u0E30\u0E27\u0E31\u0E15\u0E34\u0E01\u0E32\u0E23\u0E43\u0E0A\u0E49\u0E07\u0E32\u0E19 (Audit Logs)', '\u0E1A\u0E31\u0E19\u0E17\u0E36\u0E01\u0E01\u0E32\u0E23\u0E25\u0E47\u0E2D\u0E01\u0E2D\u0E34\u0E19, \u0E40\u0E04\u0E23\u0E37\u0E48\u0E2D\u0E07\u0E44\u0E21\u0E48\u0E15\u0E23\u0E07, \u0E41\u0E1A\u0E19/\u0E1B\u0E25\u0E14\u0E41\u0E1A\u0E19 \u0E41\u0E25\u0E30\u0E01\u0E32\u0E23\u0E08\u0E31\u0E14\u0E01\u0E32\u0E23\u0E42\u0E14\u0E22\u0E41\u0E2D\u0E14\u0E21\u0E34\u0E19'],
    };

    window.switchTab = (tab) => {
      $('viewKeys').classList.toggle('hidden', tab !== 'keys');
      $('viewReleases').classList.toggle('hidden', tab !== 'releases');
      $('viewLogs').classList.toggle('hidden', tab !== 'logs');
      $('tabKeys').classList.toggle('active', tab === 'keys');
      $('tabReleases').classList.toggle('active', tab === 'releases');
      $('tabLogs').classList.toggle('active', tab === 'logs');
      $('pageTitle').textContent = TAB_META[tab][0];
      $('pageSub').textContent = TAB_META[tab][1];
    };

    function showToast(msg) {
      const el = $('toast');
      el.textContent = '[OK] ' + msg;
      el.classList.add('show');
      clearTimeout(toastTimer);
      toastTimer = setTimeout(() => el.classList.remove('show'), 2400);
    }

    function setLoading(show, text = '\u0E01\u0E33\u0E25\u0E31\u0E07\u0E42\u0E2B\u0E25\u0E14...') {
      $('loadingText').textContent = '[SYSTEM] ' + text;
      $('loadingOverlay').classList.toggle('hidden', !show);
    }

    function lockDashboard(errMsg = '') {
      activeKey = '';
      allKeys = [];
      sessionStorage.removeItem('pb_admin_key');
      $('keysBody').innerHTML = '';
      $('logsBody').innerHTML = '';
      $('releasesBody').innerHTML = '';
      $('genOut').style.display = 'none';
      $('genOut').textContent = '';
      $('dashboard').classList.add('hidden');
      $('loginGate').classList.remove('hidden');
      $('loginErr').textContent = errMsg;
    }

    async function api(path, opts = {}) {
      const res = await fetch(path, {
        ...opts,
        headers: {
          'Content-Type': 'application/json',
          'X-Admin-Key': activeKey,
          ...(opts.headers || {}),
        },
      });
      const data = await res.json();
      if (res.status === 401) {
        lockDashboard('[ERR] \u0E23\u0E2B\u0E31\u0E2A\u0E1C\u0E48\u0E32\u0E19\u0E41\u0E2D\u0E14\u0E21\u0E34\u0E19 (PB_ADMIN_KEY) \u0E44\u0E21\u0E48\u0E16\u0E39\u0E01\u0E15\u0E49\u0E2D\u0E07');
        throw new Error('unauthorized');
      }
      if (!res.ok) throw new Error(data.reason || 'HTTP ' + res.status);
      return data;
    }

    function fmtTs(ts) {
      if (!ts) return '-';
      return new Date(ts * 1000).toLocaleString('th-TH');
    }

    function esc(s) {
      return String(s ?? '').replace(/[&<>"']/g, (m) => ({ '&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;' }[m]));
    }

    function updateStats() {
      $('stTotal').textContent = allKeys.length;
      $('navKeyCnt').textContent = allKeys.length;
      $('stActive').textContent = allKeys.filter((k) => k.status === 'active').length;
      $('stUnused').textContent = allKeys.filter((k) => k.status === 'unused').length;
      $('stRevoked').textContent = allKeys.filter((k) => k.status === 'revoked').length;
    }

    function renderKeys() {
      updateStats();
      const q = $('search').value.trim().toLowerCase();
      const st = $('statusFilter').value;
      const rows = allKeys.filter((k) => {
        if (st !== 'all' && k.status !== st) return false;
        if (!q) return true;
        return (
          (k.key_code || '').toLowerCase().includes(q) ||
          (k.note || '').toLowerCase().includes(q) ||
          (k.hwid || '').toLowerCase().includes(q) ||
          (k.ban_reason || '').toLowerCase().includes(q)
        );
      });
      if (rows.length === 0) {
        $('keysBody').innerHTML = '<tr><td colspan="7" class="muted" style="text-align:center;padding:22px;">-- \u0E44\u0E21\u0E48\u0E1E\u0E1A\u0E23\u0E32\u0E22\u0E01\u0E32\u0E23\u0E04\u0E35\u0E22\u0E4C --</td></tr>';
        return;
      }
      const nowSec = Math.floor(Date.now() / 1000);
      $('keysBody').innerHTML = rows.map((k) => {
        const isBanned = k.status === 'revoked';
        const isExpired = !isBanned && k.expires_at && k.expires_at <= nowSec;
        const badgeCls = isBanned ? 'revoked' : isExpired ? 'revoked' : esc(k.status);
        const badgeTxt = isExpired ? '\u0E2B\u0E21\u0E14\u0E2D\u0E32\u0E22\u0E38' : (STATUS_TH[k.status] || esc(k.status));
        const reasonHtml = isBanned && k.ban_reason ? \`<span class="ban-reason">\u0E2A\u0E32\u0E40\u0E2B\u0E15\u0E38: \${esc(k.ban_reason)}</span>\` : '';
        const banBtn = isBanned
          ? \`<button class="sm" onclick="unbanKey('\${k.key_code}')">\u0E1B\u0E25\u0E14\u0E41\u0E1A\u0E19</button>\`
          : \`<button class="danger sm" onclick="revokeKey('\${k.key_code}')">\u0E41\u0E1A\u0E19</button>\`;
        const rowStyle = isExpired ? ' style="background:rgba(255,92,114,.06);"' : '';
        const expStyle = isExpired ? ' style="color:var(--red);font-weight:600;"' : '';
        return \`
          <tr\${rowStyle}>
            <td class="mono">\${esc(k.key_code)}</td>
            <td class="mono">\${esc(k.plan)} \${k.game === 'sfgo' ? '<span class="badge" style="background:#1f5fc0;color:#fff">SFGO</span>' : '<span class="badge" style="background:#333;color:#bbb">PB</span>'}\${(!k.activated_at && k.bonus_seconds > 0) ? ' <span class="badge active">+' + (k.bonus_seconds >= 86400 && k.bonus_seconds % 86400 === 0 ? (k.bonus_seconds / 86400) + 'd' : Math.round(k.bonus_seconds / 3600) + 'h') + '</span>' : ''}</td>
            <td><span class="badge \${badgeCls}">\${badgeTxt}</span>\${reasonHtml}</td>
            <td class="mono muted">\${k.hwid ? esc(k.hwid.slice(0, 14)) + '\u2026' : '-'}</td>
            <td class="muted"\${expStyle}>\${fmtTs(k.expires_at)}</td>
            <td>\${esc(k.note || '-')}</td>
            <td class="row">
              <button class="sec sm" onclick="copyText('\${k.key_code}')">\u0E04\u0E31\u0E14\u0E25\u0E2D\u0E01</button>
              <button class="sec sm" onclick="editNote('\${k.key_code}')">\u0E41\u0E01\u0E49\u0E42\u0E19\u0E49\u0E15</button>
              <button class="sec sm" onclick="resetHwid('\${k.key_code}')">\u0E23\u0E35\u0E40\u0E0B\u0E47\u0E15\u0E40\u0E04\u0E23\u0E37\u0E48\u0E2D\u0E07</button>
              <button class="sec sm" onclick="extendKey('\${k.key_code}')">+\u0E40\u0E27\u0E25\u0E32</button>
              \${banBtn}
            </td>
          </tr>
        \`;
      }).join('');
    }

    async function loadKeys() {
      const data = await api('/api/admin/keys');
      allKeys = data.keys || [];
      renderKeys();
    }

    async function loadLogs() {
      const data = await api('/api/admin/logs?limit=50');
      const logs = data.logs || [];
      if (logs.length === 0) {
        $('logsBody').innerHTML = '<tr><td colspan="6" class="muted" style="text-align:center;padding:22px;">-- \u0E22\u0E31\u0E07\u0E44\u0E21\u0E48\u0E21\u0E35\u0E1B\u0E23\u0E30\u0E27\u0E31\u0E15\u0E34\u0E01\u0E32\u0E23\u0E43\u0E0A\u0E49\u0E07\u0E32\u0E19 --</td></tr>';
        return;
      }
      $('logsBody').innerHTML = logs.map((l) => \`
        <tr>
          <td class="muted">\${fmtTs(l.ts)}</td>
          <td>\${ACTION_TH[l.action] || esc(l.action)}</td>
          <td class="mono">\${esc(l.key_code || '-')}</td>
          <td class="mono muted">\${l.hwid ? esc(l.hwid.slice(0, 14)) + '\u2026' : '-'}</td>
          <td class="mono muted">\${esc(l.ip || '-')}</td>
          <td class="muted">\${esc(l.detail || '-')}</td>
        </tr>
      \`).join('');
    }

    async function loadReleases() {
      const data = await api('/api/admin/releases');
      const list = data.releases || [];
      if (list.length === 0) {
        $('releasesBody').innerHTML = '<tr><td colspan="6" class="muted" style="text-align:center;padding:22px;">-- \u0E22\u0E31\u0E07\u0E44\u0E21\u0E48\u0E21\u0E35\u0E1B\u0E23\u0E30\u0E27\u0E31\u0E15\u0E34\u0E40\u0E27\u0E2D\u0E23\u0E4C\u0E0A\u0E31\u0E19\u0E2D\u0E31\u0E1B\u0E40\u0E14\u0E15 --</td></tr>';
        return;
      }
      $('releasesBody').innerHTML = list.map((r) => \`
        <tr>
          <td><span class="badge active mono">v\${esc(r.version)}</span></td>
          <td>\${r.min_version === r.version ? '<span class="badge revoked">\u0E1A\u0E31\u0E07\u0E04\u0E31\u0E1A</span>' : '<span class="badge unused">\u0E44\u0E21\u0E48\u0E1A\u0E31\u0E07\u0E04\u0E31\u0E1A</span>'}</td>
          <td class="mono muted">\${r.sha256 ? esc(r.sha256.slice(0, 14)) + '\u2026' : '-'}</td>
          <td class="mono muted">\${esc(r.download_url || '(Worker Proxy)')}</td>
          <td>\${esc(r.notes || '-')}</td>
          <td class="muted">\${fmtTs(r.created_at)}</td>
        </tr>
      \`).join('');
    }

    async function unlockWithKey(key) {
      const trimmed = String(key || '').trim();
      if (!trimmed) return;
      activeKey = trimmed;
      $('loginErr').textContent = '';
      setLoading(true, '\u0E01\u0E33\u0E25\u0E31\u0E07\u0E15\u0E23\u0E27\u0E08\u0E2A\u0E2D\u0E1A Admin Key...');
      try {
        await Promise.all([loadKeys(), loadLogs(), loadReleases()]);
        sessionStorage.setItem('pb_admin_key', activeKey);
        $('loginGate').classList.add('hidden');
        $('dashboard').classList.remove('hidden');
      } catch (e) {
        if (e.message !== 'unauthorized') lockDashboard('[ERR] \u0E40\u0E0A\u0E37\u0E48\u0E2D\u0E21\u0E15\u0E48\u0E2D\u0E44\u0E21\u0E48\u0E2A\u0E33\u0E40\u0E23\u0E47\u0E08: ' + e.message);
      } finally {
        setLoading(false);
      }
    }

    window.copyText = (txt) => { navigator.clipboard.writeText(txt); showToast('\u0E04\u0E31\u0E14\u0E25\u0E2D\u0E01\u0E04\u0E35\u0E22\u0E4C\u0E41\u0E25\u0E49\u0E27: ' + txt); };

    window.editNote = async (key) => {
      const curNote = allKeys.find((x) => x.key_code === key)?.note || '';
      const note = prompt('\u0E41\u0E01\u0E49\u0E44\u0E02\u0E2B\u0E21\u0E32\u0E22\u0E40\u0E2B\u0E15\u0E38\u0E02\u0E2D\u0E07\u0E04\u0E35\u0E22\u0E4C ' + key + ' :', curNote);
      if (note === null) return;
      setLoading(true, '\u0E01\u0E33\u0E25\u0E31\u0E07\u0E1A\u0E31\u0E19\u0E17\u0E36\u0E01\u0E2B\u0E21\u0E32\u0E22\u0E40\u0E2B\u0E15\u0E38...');
      try {
        await api('/api/admin/keys/note', { method: 'POST', body: JSON.stringify({ key, note }) });
        await Promise.all([loadKeys(), loadLogs()]);
        showToast('\u0E2D\u0E31\u0E1B\u0E40\u0E14\u0E15\u0E2B\u0E21\u0E32\u0E22\u0E40\u0E2B\u0E15\u0E38\u0E41\u0E25\u0E49\u0E27');
      } finally { setLoading(false); }
    };

    window.resetHwid = async (key) => {
      setLoading(true, '\u0E01\u0E33\u0E25\u0E31\u0E07\u0E23\u0E35\u0E40\u0E0B\u0E47\u0E15\u0E23\u0E2B\u0E31\u0E2A\u0E40\u0E04\u0E23\u0E37\u0E48\u0E2D\u0E07...');
      try {
        await api('/api/admin/keys/reset-hwid', { method: 'POST', body: JSON.stringify({ key }) });
        await Promise.all([loadKeys(), loadLogs()]);
        showToast('\u0E23\u0E35\u0E40\u0E0B\u0E47\u0E15\u0E40\u0E04\u0E23\u0E37\u0E48\u0E2D\u0E07\u0E43\u0E2B\u0E49 ' + key + ' \u0E41\u0E25\u0E49\u0E27');
      } finally { setLoading(false); }
    };

    window.revokeKey = async (key) => {
      const reason = prompt('\u0E23\u0E30\u0E1A\u0E38\u0E2A\u0E32\u0E40\u0E2B\u0E15\u0E38\u0E01\u0E32\u0E23\u0E41\u0E1A\u0E19\u0E04\u0E35\u0E22\u0E4C ' + key + ' :', '\u0E41\u0E1A\u0E19\u0E42\u0E14\u0E22\u0E41\u0E2D\u0E14\u0E21\u0E34\u0E19');
      if (reason === null) return;
      setLoading(true, '\u0E01\u0E33\u0E25\u0E31\u0E07\u0E41\u0E1A\u0E19\u0E04\u0E35\u0E22\u0E4C...');
      try {
        await api('/api/admin/keys/revoke', { method: 'POST', body: JSON.stringify({ key, reason }) });
        await Promise.all([loadKeys(), loadLogs()]);
        showToast('\u0E41\u0E1A\u0E19\u0E04\u0E35\u0E22\u0E4C ' + key + ' \u0E41\u0E25\u0E49\u0E27');
      } finally { setLoading(false); }
    };

    window.unbanKey = async (key) => {
      if (!confirm('\u0E22\u0E37\u0E19\u0E22\u0E31\u0E19\u0E1B\u0E25\u0E14\u0E41\u0E1A\u0E19\u0E04\u0E35\u0E22\u0E4C ' + key + ' ?')) return;
      setLoading(true, '\u0E01\u0E33\u0E25\u0E31\u0E07\u0E1B\u0E25\u0E14\u0E41\u0E1A\u0E19\u0E04\u0E35\u0E22\u0E4C...');
      try {
        await api('/api/admin/keys/unban', { method: 'POST', body: JSON.stringify({ key }) });
        await Promise.all([loadKeys(), loadLogs()]);
        showToast('\u0E1B\u0E25\u0E14\u0E41\u0E1A\u0E19\u0E04\u0E35\u0E22\u0E4C ' + key + ' \u0E41\u0E25\u0E49\u0E27');
      } finally { setLoading(false); }
    };

    window.extendKey = async (key) => {
      const raw = prompt('\u0E23\u0E30\u0E1A\u0E38\u0E40\u0E27\u0E25\u0E32\u0E17\u0E35\u0E48\u0E15\u0E49\u0E2D\u0E07\u0E01\u0E32\u0E23\u0E40\u0E1E\u0E34\u0E48\u0E21\u0E43\u0E2B\u0E49 ' + key + ' (\u0E40\u0E0A\u0E48\u0E19 3h = 3 \u0E0A\u0E21., 7d \u0E2B\u0E23\u0E37\u0E2D 7 = 7 \u0E27\u0E31\u0E19):', '3h');
      if (!raw) return;
      const s = raw.trim().toLowerCase();
      let days = 0, hours = 0;
      if (s.endsWith('h')) hours = Number(s.slice(0, -1));
      else if (s.endsWith('d')) days = Number(s.slice(0, -1));
      else days = Number(s);
      if ((!days && !hours) || days < 0 || hours < 0) {
        alert('\u0E23\u0E39\u0E1B\u0E41\u0E1A\u0E1A\u0E44\u0E21\u0E48\u0E16\u0E39\u0E01\u0E15\u0E49\u0E2D\u0E07 (\u0E15\u0E31\u0E27\u0E2D\u0E22\u0E48\u0E32\u0E07: 3h, 12h, 7d, 30)');
        return;
      }
      setLoading(true, '\u0E01\u0E33\u0E25\u0E31\u0E07\u0E15\u0E48\u0E2D\u0E2D\u0E32\u0E22\u0E38\u0E04\u0E35\u0E22\u0E4C...');
      try {
        await api('/api/admin/keys/extend', { method: 'POST', body: JSON.stringify({ key, days, hours }) });
        await Promise.all([loadKeys(), loadLogs()]);
        showToast('\u0E15\u0E48\u0E2D\u0E2D\u0E32\u0E22\u0E38 ' + key + ' +' + (hours ? hours + ' \u0E0A\u0E21.' : days + ' \u0E27\u0E31\u0E19') + ' \u0E41\u0E25\u0E49\u0E27');
      } finally { setLoading(false); }
    };

    $('loginForm').onsubmit = (e) => { e.preventDefault(); unlockWithKey($('adminKey').value); };
    $('btnLogout').onclick = () => { $('adminKey').value = ''; lockDashboard(''); };
    $('btnRefreshAll').onclick = async () => {
      setLoading(true, '\u0E01\u0E33\u0E25\u0E31\u0E07\u0E23\u0E35\u0E40\u0E1F\u0E23\u0E0A\u0E02\u0E49\u0E2D\u0E21\u0E39\u0E25\u0E17\u0E31\u0E49\u0E07\u0E2B\u0E21\u0E14...');
      try { await Promise.all([loadKeys(), loadLogs(), loadReleases()]); showToast('\u0E2D\u0E31\u0E1B\u0E40\u0E14\u0E15\u0E02\u0E49\u0E2D\u0E21\u0E39\u0E25\u0E41\u0E25\u0E49\u0E27'); }
      finally { setLoading(false); }
    };

    $('btnTrace').onclick = async () => {
      const raw = ($('traceInput').value || '').trim();
      const m = raw.match(/pb-wm:([0-9a-f]{16})/i) || raw.match(/__pb_wms*=s*["']([0-9a-f]{16})["']/i) || raw.match(/\b([0-9a-f]{16})\b/i);
      if (!m) {
        $('traceResult').innerHTML = '<span style="color:var(--red);">\u0E44\u0E21\u0E48\u0E1E\u0E1A\u0E23\u0E2B\u0E31\u0E2A\u0E25\u0E32\u0E22\u0E19\u0E49\u0E33 16 \u0E2B\u0E25\u0E31\u0E01 (hex) \u0E43\u0E19\u0E02\u0E49\u0E2D\u0E04\u0E27\u0E32\u0E21\u0E17\u0E35\u0E48\u0E27\u0E32\u0E07</span>';
        return;
      }
      const wm = m[1].toLowerCase();
      setLoading(true, '\u0E01\u0E33\u0E25\u0E31\u0E07\u0E04\u0E49\u0E19\u0E2B\u0E32\u0E40\u0E08\u0E49\u0E32\u0E02\u0E2D\u0E07\u0E25\u0E32\u0E22\u0E19\u0E49\u0E33 ' + wm + '...');
      try {
        const data = await api('/api/admin/trace?wm=' + encodeURIComponent(wm));
        const list = data.matches || [];
        if (!list.length) {
          $('traceResult').innerHTML = '<span style="color:var(--amber);">\u0E44\u0E21\u0E48\u0E1E\u0E1A\u0E1B\u0E23\u0E30\u0E27\u0E31\u0E15\u0E34\u0E25\u0E32\u0E22\u0E19\u0E49\u0E33 ' + esc(wm) + '</span>';
          return;
        }
        $('traceResult').innerHTML = list.map((r) => \`
          <div class="row" style="justify-content:space-between;padding:10px 12px;border:1px solid rgba(255,92,114,.4);border-radius:8px;background:rgba(255,92,114,.08);margin-top:6px;">
            <div>
              <strong class="mono" style="color:var(--red);">\${esc(r.key_code)}</strong>
              <span class="muted"> (\${esc(r.plan || '-')} \xB7 \u0E42\u0E19\u0E49\u0E15: \${esc(r.note || '-')})</span><br/>
              <span class="mono muted">HWID: \${esc(r.hwid || '-')} \xB7 IP: \${esc(r.ip || '-')} \xB7 \u0E40\u0E27\u0E25\u0E32: \${fmtTs(r.ts)}</span>
            </div>
            <button class="danger sm" onclick="revokeKey('\${esc(r.key_code)}')">\u0E41\u0E1A\u0E19\u0E04\u0E35\u0E22\u0E4C\u0E19\u0E35\u0E49\u0E17\u0E31\u0E19\u0E17\u0E35</button>
          </div>
        \`).join('');
      } finally { setLoading(false); }
    };
    $('search').oninput = renderKeys;
    $('statusFilter').onchange = renderKeys;

    $('btnGen').onclick = async () => {
      setLoading(true, '\u0E01\u0E33\u0E25\u0E31\u0E07\u0E2A\u0E23\u0E49\u0E32\u0E07\u0E04\u0E35\u0E22\u0E4C...');
      try {
        const data = await api('/api/admin/keys/generate', {
          method: 'POST',
          body: JSON.stringify({
            plan: $('plan').value,
            game: ($('game') && $('game').value) || 'shootingpoint',
            count: Number($('count').value || 1),
            custom_key: $('customKey').value.trim(),
            note: $('note').value.trim(),
          }),
        });
        $('customKey').value = '';
        $('genOut').style.display = 'block';
        $('genOut').textContent = (data.keys || []).join('\\n');
        await Promise.all([loadKeys(), loadLogs()]);
        showToast('\u0E2A\u0E23\u0E49\u0E32\u0E07\u0E04\u0E35\u0E22\u0E4C\u0E2A\u0E33\u0E40\u0E23\u0E47\u0E08 ' + (data.keys || []).length + ' \u0E04\u0E35\u0E22\u0E4C');
      } catch (e) {
        alert(e.message);
      } finally { setLoading(false); }
    };

    $('btnCopyGen').onclick = () => {
      if ($('genOut').textContent) { navigator.clipboard.writeText($('genOut').textContent); showToast('\u0E04\u0E31\u0E14\u0E25\u0E2D\u0E01\u0E04\u0E35\u0E22\u0E4C\u0E17\u0E31\u0E49\u0E07\u0E2B\u0E21\u0E14\u0E41\u0E25\u0E49\u0E27'); }
    };

    $('btnRelease').onclick = async () => {
      const ver = $('relVer').value.trim();
      if (!ver) { $('relMsg').textContent = '[ERR] \u0E01\u0E23\u0E38\u0E13\u0E32\u0E01\u0E23\u0E2D\u0E01\u0E40\u0E25\u0E02\u0E40\u0E27\u0E2D\u0E23\u0E4C\u0E0A\u0E31\u0E19'; return; }
      setLoading(true, '\u0E01\u0E33\u0E25\u0E31\u0E07\u0E1A\u0E31\u0E19\u0E17\u0E36\u0E01\u0E40\u0E27\u0E2D\u0E23\u0E4C\u0E0A\u0E31\u0E19\u0E43\u0E2B\u0E21\u0E48...');
      try {
        await api('/api/admin/releases', {
          method: 'POST',
          body: JSON.stringify({
            version: ver,
            force: $('relForce').checked,
            sha256: $('relSha').value.trim(),
            download_url: $('relUrl').value.trim(),
            notes: $('relNotes').value.trim(),
          }),
        });
        $('relMsg').textContent = '[OK] \u0E1A\u0E31\u0E19\u0E17\u0E36\u0E01\u0E40\u0E27\u0E2D\u0E23\u0E4C\u0E0A\u0E31\u0E19 v' + ver + ' \u0E40\u0E23\u0E35\u0E22\u0E1A\u0E23\u0E49\u0E2D\u0E22';
        await loadReleases();
        showToast('\u0E1A\u0E31\u0E19\u0E17\u0E36\u0E01\u0E40\u0E27\u0E2D\u0E23\u0E4C\u0E0A\u0E31\u0E19 v' + ver + ' \u0E41\u0E25\u0E49\u0E27');
      } catch (e) {
        $('relMsg').textContent = '[ERR] ' + e.message;
      } finally { setLoading(false); }
    };

    const saved = sessionStorage.getItem('pb_admin_key');
    if (saved) { $('adminKey').value = saved; unlockWithKey(saved); }
  <\/script>
</body>
</html>`;

// src/crypto.mjs
var encoder = new TextEncoder();
function bytesToBase64(bytes) {
  let binary = "";
  for (let i = 0; i < bytes.length; i++) {
    binary += String.fromCharCode(bytes[i]);
  }
  return btoa(binary);
}
__name(bytesToBase64, "bytesToBase64");
function base64ToBytes(b64) {
  const clean = b64.replace(/\s+/g, "");
  const binary = atob(clean);
  const out = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    out[i] = binary.charCodeAt(i);
  }
  return out;
}
__name(base64ToBytes, "base64ToBytes");
function pemToDerBytes(pem) {
  const normalized = String(pem || "").replace(/\\n/g, "\n").replace(/-----BEGIN [^-]+-----/g, "").replace(/-----END [^-]+-----/g, "").replace(/\s+/g, "");
  if (!normalized) {
    throw new Error("empty_pem_key");
  }
  return base64ToBytes(normalized);
}
__name(pemToDerBytes, "pemToDerBytes");
async function importEd25519PrivateKey(pem) {
  const der = pemToDerBytes(pem);
  return crypto.subtle.importKey("pkcs8", der, { name: "Ed25519" }, false, ["sign"]);
}
__name(importEd25519PrivateKey, "importEd25519PrivateKey");
async function signJsonPayload(privateKey, obj) {
  const raw = encoder.encode(JSON.stringify(obj));
  const sigBuf = await crypto.subtle.sign("Ed25519", privateKey, raw);
  return {
    payload_b64: bytesToBase64(raw),
    sig_b64: bytesToBase64(new Uint8Array(sigBuf))
  };
}
__name(signJsonPayload, "signJsonPayload");
function timingSafeEqualStr(a, b) {
  const ab = encoder.encode(String(a ?? ""));
  const bb = encoder.encode(String(b ?? ""));
  if (ab.length !== bb.length) return false;
  let diff = 0;
  for (let i = 0; i < ab.length; i++) {
    diff |= ab[i] ^ bb[i];
  }
  return diff === 0;
}
__name(timingSafeEqualStr, "timingSafeEqualStr");

// src/db.mjs
var PLAN_SECONDS = {
  "1h": 3600,
  "3h": 3 * 3600,
  "6h": 6 * 3600,
  "12h": 12 * 3600,
  "1d": 86400,
  "7d": 7 * 86400,
  "14d": 14 * 86400,
  "30d": 30 * 86400,
  lifetime: 100 * 365 * 86400
};
var GAMES = {
  shootingpoint: { url: "https://shootingpoint.xyz/", label: "ShootingPoint" },
  sfgo: { url: "https://sfgo.net/", label: "Special Force GO (SFGO)" }
};
var BUNDLE_KEYS = [
  "esp_js",
  "patch_core_js",
  "guard_loader_js",
  "mobile_spoof_js",
  "state_bridge_js"
];
function formatKeyCode() {
  const bytes = new Uint8Array(6);
  crypto.getRandomValues(bytes);
  const hex = Array.from(bytes, (b) => b.toString(16).padStart(2, "0")).join("").toUpperCase();
  return `YORU-${hex.slice(0, 4)}-${hex.slice(4, 8)}-${hex.slice(8, 12)}`;
}
__name(formatKeyCode, "formatKeyCode");
var D1LicenseDb = class {
  static {
    __name(this, "D1LicenseDb");
  }
  constructor(d1, opts = {}) {
    this.db = d1;
    this.webhookUrl = opts.webhookUrl || "";
    this.waitUntil = typeof opts.waitUntil === "function" ? opts.waitUntil : null;
  }
  async log(keyCode, hwid, ip, action, detail = "", webhookOverride) {
    const now = Math.floor(Date.now() / 1e3);
    /* the client activates, then re-checks right after -> three identical rows
       and three Discord pings for one login. Collapse repeated identical
       events inside a short window. */
    const dup = await this.db.prepare(
      "SELECT 1 AS x FROM audit_logs WHERE action = ? AND ifnull(key_code,'') = ifnull(?,'') AND ifnull(hwid,'') = ifnull(?,'') AND ts > ? LIMIT 1"
    ).bind(action, keyCode || null, hwid || null, now - 90).first();
    if (dup) return;
    await this.db.prepare("INSERT INTO audit_logs (ts, key_code, hwid, ip, action, detail) VALUES (?, ?, ?, ?, ?, ?)").bind(now, keyCode || null, hwid || null, ip || null, action, detail).run();
    const target = webhookOverride === undefined ? this.webhookUrl : webhookOverride;
    if (target) {
      const act = String(action || "");
      const color = act.includes("fail") || act.includes("expired") || act.includes("revoke") ? 12542314 : act.startsWith("activate_") ? 10731148 : 8962256;
      const emoji = act.includes("fail") || act.includes("expired") || act.includes("revoke") ? "\u{1F534}" : act.startsWith("activate_") ? "\u{1F7E2}" : "\u{1F535}";
      const fields = [];
      if (keyCode) fields.push({ name: "\u{1F511} Key", value: `\`${keyCode}\``, inline: true });
      if (hwid) fields.push({ name: "\u{1F4BB} HWID", value: `\`${String(hwid).slice(0, 16)}\u2026\``, inline: true });
      if (ip) fields.push({ name: "\u{1F310} IP", value: `\`${ip}\``, inline: true });
      if (detail) fields.push({ name: "\u{1F4DD} Detail", value: String(detail).slice(0, 200), inline: false });
      const p = fetch(target, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          embeds: [
            {
              title: `${emoji} ${act}`,
              color,
              fields,
              timestamp: new Date(now * 1e3).toISOString(),
              footer: { text: "YORU License Server" }
            }
          ]
        })
      }).catch(() => {
      });
      if (this.waitUntil) this.waitUntil(p);
    }
  }
  async generateKeys(plan, count = 1, note = "", customKey = "", game = "shootingpoint") {
    if (!Object.hasOwn(PLAN_SECONDS, plan)) {
      throw new Error(`Invalid plan: ${plan} (allowed: ${Object.keys(PLAN_SECONDS).join(", ")})`);
    }
    if (!Object.hasOwn(GAMES, game)) game = "shootingpoint";
    const now = Math.floor(Date.now() / 1e3);
    const custom = String(customKey || "").trim().toUpperCase();
    if (custom) {
      if (custom.length < 3 || custom.length > 64 || !/^[A-Z0-9_-]+$/.test(custom)) {
        throw new Error("รูปแบบรหัสไม่ถูกต้อง (ใช้ได้เฉพาะ A-Z, 0-9, -, _ ยาว 3-64 ตัว)");
      }
      const existing = await this.db.prepare("SELECT 1 FROM keys WHERE key_code = ?").bind(custom).first();
      if (existing) {
        throw new Error("คีย์นั้นมีอยู่แล้วในระบบ (ห้ามซ้ำ)");
      }
      await this.db.prepare("INSERT INTO keys (key_code, plan, status, note, created_at, game) VALUES (?, ?, ?, ?, ?, ?)").bind(custom, plan, "unused", String(note || ""), now, game).run();
      await this.log(custom, null, null, "admin_generate", `plan=${plan} game=${game} custom=1`);
      return [custom];
    }
    const n = Math.max(1, Math.min(500, Number(count) || 1));
    const created = [];
    const stmts = [];
    for (let i = 0; i < n; i++) {
      const code = formatKeyCode();
      created.push(code);
      stmts.push(
        this.db.prepare("INSERT INTO keys (key_code, plan, status, note, created_at, game) VALUES (?, ?, ?, ?, ?, ?)").bind(code, plan, "unused", String(note || ""), now, game)
      );
    }
    if (typeof this.db.batch === "function") {
      await this.db.batch(stmts);
    } else {
      for (const s of stmts) await s.run();
    }
    await this.log(created[0] || null, null, null, "admin_generate", `plan=${plan} game=${game} count=${n}`);
    return created;
  }
  async activateKey(keyCode, hwid, ip = "", expectedGame = "") {
    const code = String(keyCode || "").trim().toUpperCase();
    const hw = String(hwid || "").trim();
    if (!code || hw.length < 8) {
      return { ok: false, status: 400, reason: "invalid_request" };
    }
    const row = await this.db.prepare("SELECT * FROM keys WHERE key_code = ?").bind(code).first();
    if (!row) {
      await this.log(code, hw, ip, "activate_fail", "not_found");
      return { ok: false, status: 403, reason: "key_not_found" };
    }
    // per-game isolation: a shootingpoint key can't run SFGO and vice-versa
    if (expectedGame && (row.game || "shootingpoint") !== expectedGame) {
      await this.log(code, hw, ip, "activate_fail", `wrong_game:${row.game}->want:${expectedGame}`);
      return { ok: false, status: 403, reason: "wrong_game", game: row.game || "shootingpoint" };
    }
    if (row.status === "revoked") {
      await this.log(code, hw, ip, "activate_fail", row.ban_reason || "revoked");
      return { ok: false, status: 403, reason: "key_revoked", ban_reason: row.ban_reason || "" };
    }
    const now = Math.floor(Date.now() / 1e3);
    let expiresAt = row.expires_at;
    if (!row.activated_at) {
      const baseDur = PLAN_SECONDS[row.plan] ?? PLAN_SECONDS["1d"];
      const bonusDur = Number(row.bonus_seconds || 0);
      const dur = baseDur + (Number.isFinite(bonusDur) && bonusDur > 0 ? bonusDur : 0);
      const defaultExp = now + dur;
      expiresAt = row.expires_at && row.expires_at > defaultExp ? row.expires_at : defaultExp;
      await this.db.prepare("UPDATE keys SET hwid = ?, activated_at = ?, expires_at = ?, status = ? WHERE key_code = ?").bind(hw, now, expiresAt, "active", code).run();
      await this.log(code, hw, ip, "activate_first", `plan=${row.plan}`);
    } else {
      if (expiresAt && now >= expiresAt) {
        await this.log(code, hw, ip, "activate_fail", "expired");
        return { ok: false, status: 403, reason: "key_expired", expires_at: expiresAt };
      }
      if (!row.hwid) {
        await this.db.prepare("UPDATE keys SET hwid = ? WHERE key_code = ?").bind(hw, code).run();
        await this.log(code, hw, ip, "activate_rebind", "hwid_rebound");
      } else if (row.hwid !== hw) {
        await this.log(code, hw, ip, "activate_fail", "hwid_mismatch");
        return { ok: false, status: 403, reason: "hwid_mismatch" };
      } else {
        await this.log(code, hw, ip, "activate_ok", "existing");
      }
    }
    return {
      ok: true,
      status: 200,
      key_code: code,
      plan: row.plan,
      game: row.game || "shootingpoint",
      expires_at: expiresAt,
      server_time: now
    };
  }
  async heartbeatKey(keyCode, hwid, ip = "") {
    const code = String(keyCode || "").trim().toUpperCase();
    const hw = String(hwid || "").trim();
    const row = await this.db.prepare("SELECT * FROM keys WHERE key_code = ?").bind(code).first();
    if (!row) return { ok: false, reason: "key_not_found" };
    if (row.status !== "active") {
      return { ok: false, reason: "key_revoked", ban_reason: row.ban_reason || "" };
    }
    if (row.hwid && row.hwid !== hw) return { ok: false, reason: "hwid_mismatch" };
    const now = Math.floor(Date.now() / 1e3);
    if (row.expires_at && now >= row.expires_at) {
      await this.log(code, hw, ip, "heartbeat_expired", "");
      return { ok: false, reason: "key_expired" };
    }
    return { ok: true, expires_at: row.expires_at, server_time: now };
  }
  async revokeKey(keyCode, reason = "\u0E41\u0E1A\u0E19\u0E42\u0E14\u0E22\u0E41\u0E2D\u0E14\u0E21\u0E34\u0E19") {
    const code = String(keyCode || "").trim().toUpperCase();
    const banReason = String(reason || "\u0E41\u0E1A\u0E19\u0E42\u0E14\u0E22\u0E41\u0E2D\u0E14\u0E21\u0E34\u0E19").trim();
    const res = await this.db.prepare("UPDATE keys SET status = ?, ban_reason = ? WHERE key_code = ?").bind("revoked", banReason, code).run();
    await this.log(code, null, null, "admin_revoke", banReason);
    return (res.meta?.changes ?? 0) > 0;
  }
  async unbanKey(keyCode) {
    const code = String(keyCode || "").trim().toUpperCase();
    const row = await this.db.prepare("SELECT activated_at FROM keys WHERE key_code = ?").bind(code).first();
    if (!row) return false;
    const nextStatus = row.activated_at ? "active" : "unused";
    const res = await this.db.prepare("UPDATE keys SET status = ?, ban_reason = ? WHERE key_code = ?").bind(nextStatus, "", code).run();
    await this.log(code, null, null, "admin_unban", `restored=${nextStatus}`);
    return (res.meta?.changes ?? 0) > 0;
  }
  async resetHwid(keyCode) {
    const code = String(keyCode || "").trim().toUpperCase();
    const res = await this.db.prepare("UPDATE keys SET hwid = NULL WHERE key_code = ?").bind(code).run();
    await this.log(code, null, null, "admin_reset_hwid", "");
    return (res.meta?.changes ?? 0) > 0;
  }
  async updateNote(keyCode, note) {
    const code = String(keyCode || "").trim().toUpperCase();
    const text = String(note ?? "").trim().slice(0, 200);
    const res = await this.db.prepare("UPDATE keys SET note = ? WHERE key_code = ?").bind(text, code).run();
    await this.log(code, null, null, "admin_note", text);
    return (res.meta?.changes ?? 0) > 0;
  }
  async extendKey(keyCode, days = 0, hours = 0) {
    const code = String(keyCode || "").trim().toUpperCase();
    const addDays = Number(days) || 0;
    const addHours = Number(hours) || 0;
    const totalSeconds = Math.floor(addDays * 86400 + addHours * 3600);
    if (!Number.isFinite(totalSeconds) || totalSeconds <= 0 || totalSeconds > 3650 * 86400) {
      throw new Error("invalid_duration");
    }
    const row = await this.db.prepare("SELECT * FROM keys WHERE key_code = ?").bind(code).first();
    if (!row) return { changed: false, expires_at: null };
    const label = addHours > 0 && addDays === 0 ? `+${addHours}h` : `+${addDays}d${addHours > 0 ? `${addHours}h` : ""}`;
    if (!row.activated_at) {
      const nextBonus = (Number(row.bonus_seconds || 0) || 0) + totalSeconds;
      const res2 = await this.db.prepare("UPDATE keys SET bonus_seconds = ?, expires_at = NULL WHERE key_code = ?").bind(nextBonus, code).run();
      await this.log(code, null, null, "admin_extend", `${label} (unused_bonus)`);
      return { changed: (res2.meta?.changes ?? 0) > 0, expires_at: null, bonus_seconds: nextBonus };
    }
    const now = Math.floor(Date.now() / 1e3);
    const base = row.expires_at && row.expires_at > now ? row.expires_at : now;
    const nextExpires = base + totalSeconds;
    const nextStatus = row.status === "revoked" ? "revoked" : row.activated_at ? "active" : row.status;
    const res = await this.db.prepare("UPDATE keys SET expires_at = ?, status = ? WHERE key_code = ?").bind(nextExpires, nextStatus, code).run();
    await this.log(code, null, null, "admin_extend", label);
    return { changed: (res.meta?.changes ?? 0) > 0, expires_at: nextExpires };
  }
  async listKeys(limit = 200) {
    const n = Math.max(1, Math.min(500, Number(limit) || 200));
    const { results } = await this.db.prepare("SELECT * FROM keys ORDER BY created_at DESC LIMIT ?").bind(n).all();
    return results || [];
  }
  async listAuditLogs(limit = 100) {
    const n = Math.max(1, Math.min(500, Number(limit) || 100));
    const { results } = await this.db.prepare("SELECT * FROM audit_logs ORDER BY id DESC LIMIT ?").bind(n).all();
    return results || [];
  }
  async setRelease({ version, min_version, sha256, download_url, notes = "" }) {
    if (!version || !min_version) {
      throw new Error("version_and_min_version_required");
    }
    const now = Math.floor(Date.now() / 1e3);
    await this.db.prepare(
      `INSERT INTO releases (version, min_version, sha256, download_url, notes, created_at)
         VALUES (?, ?, ?, ?, ?, ?)
         ON CONFLICT(version) DO UPDATE SET
           min_version = excluded.min_version,
           sha256 = excluded.sha256,
           download_url = excluded.download_url,
           notes = excluded.notes`
    ).bind(
      String(version),
      String(min_version),
      String(sha256 || ""),
      String(download_url || ""),
      String(notes || ""),
      now
    ).run();
  }
  async getLatestRelease() {
    const row = await this.db.prepare("SELECT * FROM releases ORDER BY created_at DESC LIMIT 1").first();
    return row || null;
  }
  async listReleases(limit = 50) {
    const n = Math.max(1, Math.min(200, Number(limit) || 50));
    const { results } = await this.db.prepare("SELECT * FROM releases ORDER BY created_at DESC LIMIT ?").bind(n).all();
    return results || [];
  }
  async getBundles(game = "shootingpoint") {
    // shootingpoint bundles use plain names (back-compat); other games prefix "<game>:<key>".
    const prefix = game === "shootingpoint" ? "" : game + ":";
    const { results } = await this.db.prepare("SELECT name, content FROM bundles").all();
    const out = {};
    for (const k of BUNDLE_KEYS) out[k] = "";
    for (const row of results || []) {
      if (!row.name.startsWith(prefix)) continue;
      const bare = row.name.slice(prefix.length);
      if (out[bare] !== undefined) out[bare] = row.content;
    }
    return out;
  }
  async setBundles(bundleMap, game = "shootingpoint") {
    const prefix = game === "shootingpoint" ? "" : game + ":";
    const now = Math.floor(Date.now() / 1e3);
    const updated = [];
    for (const key of BUNDLE_KEYS) {
      if (typeof bundleMap?.[key] === "string") {
        await this.db.prepare(
          `INSERT INTO bundles (name, content, updated_at)
             VALUES (?, ?, ?)
             ON CONFLICT(name) DO UPDATE SET
               content = excluded.content,
               updated_at = excluded.updated_at`
        ).bind(prefix + key, bundleMap[key], now).run();
        updated.push(key);
      }
    }
    return updated;
  }
};

// src/discord-interactions.mjs
function hexToBytes(hex) {
  const clean = String(hex || "").trim();
  const out = new Uint8Array(clean.length / 2);
  for (let i = 0; i < out.length; i++) {
    out[i] = parseInt(clean.slice(i * 2, i * 2 + 2), 16);
  }
  return out;
}
__name(hexToBytes, "hexToBytes");
async function verifyDiscordSignature(request, rawBody, publicKeyHex) {
  const sigHex = request.headers.get("X-Signature-Ed25519");
  const timestamp = request.headers.get("X-Signature-Timestamp");
  if (!sigHex || !timestamp || !publicKeyHex) return false;
  try {
    const key = await crypto.subtle.importKey(
      "raw",
      hexToBytes(publicKeyHex),
      { name: "Ed25519" },
      false,
      ["verify"]
    );
    const msg = new TextEncoder().encode(timestamp + rawBody);
    return await crypto.subtle.verify("Ed25519", key, hexToBytes(sigHex), msg);
  } catch {
    return false;
  }
}
__name(verifyDiscordSignature, "verifyDiscordSignature");
async function discordApi(botToken, path, method = "GET", body = null) {
  const res = await fetch(`https://discord.com/api/v10${path}`, {
    method,
    headers: {
      Authorization: `Bot ${botToken}`,
      "Content-Type": "application/json"
    },
    body: body ? JSON.stringify(body) : void 0
  });
  if (res.status === 204) return { ok: true };
  const text = await res.text();
  try {
    return JSON.parse(text);
  } catch {
    return { raw: text, status: res.status };
  }
}
__name(discordApi, "discordApi");
function jsonResp(obj, status = 200) {
  return new Response(JSON.stringify(obj), {
    status,
    headers: { "Content-Type": "application/json" }
  });
}
__name(jsonResp, "jsonResp");
function ephemeral(content) {
  return jsonResp({ type: 4, data: { content, flags: 64 } });
}
__name(ephemeral, "ephemeral");
var TICKET_META = {
  ticket_buy: {
    prefix: "buy",
    title: "\u{1F6D2} \u0E2A\u0E31\u0E48\u0E07\u0E0B\u0E37\u0E49\u0E2D / \u0E40\u0E0A\u0E48\u0E32\u0E04\u0E35\u0E22\u0E4C YORU",
    desc: "\u0E01\u0E23\u0E38\u0E13\u0E32\u0E41\u0E08\u0E49\u0E07\u0E41\u0E1E\u0E47\u0E01\u0E40\u0E01\u0E08\u0E17\u0E35\u0E48\u0E15\u0E49\u0E2D\u0E07\u0E01\u0E32\u0E23 (`1h / 1d / 7d / 30d / Lifetime`) \u0E17\u0E35\u0E21\u0E07\u0E32\u0E19\u0E08\u0E30\u0E23\u0E35\u0E1A\u0E15\u0E2D\u0E1A\u0E01\u0E25\u0E31\u0E1A\u0E04\u0E23\u0E31\u0E1A"
  },
  ticket_support: {
    prefix: "help",
    title: "\u{1F6E0}\uFE0F \u0E41\u0E08\u0E49\u0E07\u0E1B\u0E31\u0E0D\u0E2B\u0E32 / \u0E0B\u0E31\u0E1E\u0E1E\u0E2D\u0E23\u0E4C\u0E15",
    desc: "\u0E01\u0E23\u0E38\u0E13\u0E32\u0E41\u0E08\u0E49\u0E07\u0E2D\u0E32\u0E01\u0E32\u0E23 \u0E23\u0E38\u0E48\u0E19\u0E21\u0E37\u0E2D\u0E16\u0E37\u0E2D/PC \u0E41\u0E25\u0E30\u0E01\u0E14 **\u0E04\u0E31\u0E14\u0E25\u0E2D\u0E01 Debug Log** \u0E43\u0E19\u0E41\u0E17\u0E47\u0E1A `SAFETY` \u0E2A\u0E48\u0E07\u0E21\u0E32\u0E14\u0E49\u0E27\u0E22\u0E04\u0E23\u0E31\u0E1A"
  }
};
var BRAND_COLOR = 6765239;
function buildMainPanel() {
  return {
    embeds: [
      {
        title: "\u{1F3AE} YORU \u2022 \u0E28\u0E39\u0E19\u0E22\u0E4C\u0E1A\u0E23\u0E34\u0E01\u0E32\u0E23\u0E25\u0E39\u0E01\u0E04\u0E49\u0E32",
        color: BRAND_COLOR,
        description: [
          "\u0E22\u0E34\u0E19\u0E14\u0E35\u0E15\u0E49\u0E2D\u0E19\u0E23\u0E31\u0E1A\u0E2A\u0E39\u0E48\u0E23\u0E30\u0E1A\u0E1A\u0E1A\u0E23\u0E34\u0E01\u0E32\u0E23\u0E2D\u0E31\u0E15\u0E42\u0E19\u0E21\u0E31\u0E15\u0E34 **24 \u0E0A\u0E31\u0E48\u0E27\u0E42\u0E21\u0E07** \u2014 \u0E40\u0E25\u0E37\u0E2D\u0E01\u0E40\u0E21\u0E19\u0E39\u0E14\u0E49\u0E32\u0E19\u0E25\u0E48\u0E32\u0E07\u0E44\u0E14\u0E49\u0E40\u0E25\u0E22\u0E04\u0E23\u0E31\u0E1A",
          "",
          "\u{1F504} **\u0E23\u0E35\u0E40\u0E0B\u0E47\u0E15 HWID** \u2014 \u0E22\u0E49\u0E32\u0E22\u0E04\u0E35\u0E22\u0E4C\u0E44\u0E1B\u0E40\u0E04\u0E23\u0E37\u0E48\u0E2D\u0E07\u0E43\u0E2B\u0E21\u0E48 \u0E17\u0E33\u0E40\u0E2D\u0E07\u0E44\u0E14\u0E49\u0E17\u0E31\u0E19\u0E17\u0E35",
          "\u23F1\uFE0F **\u0E40\u0E0A\u0E47\u0E04\u0E2A\u0E16\u0E32\u0E19\u0E30\u0E04\u0E35\u0E22\u0E4C** \u2014 \u0E14\u0E39\u0E40\u0E27\u0E25\u0E32\u0E04\u0E07\u0E40\u0E2B\u0E25\u0E37\u0E2D / \u0E41\u0E1E\u0E47\u0E01\u0E40\u0E01\u0E08 / \u0E2A\u0E16\u0E32\u0E19\u0E30\u0E40\u0E04\u0E23\u0E37\u0E48\u0E2D\u0E07",
          "\u{1F6E0}\uFE0F **\u0E41\u0E08\u0E49\u0E07\u0E1B\u0E31\u0E0D\u0E2B\u0E32** \u2014 \u0E40\u0E1B\u0E34\u0E14\u0E2B\u0E49\u0E2D\u0E07\u0E04\u0E38\u0E22\u0E2A\u0E48\u0E27\u0E19\u0E15\u0E31\u0E27\u0E01\u0E31\u0E1A\u0E17\u0E35\u0E21\u0E07\u0E32\u0E19",
          "\u{1F6D2} **\u0E0B\u0E37\u0E49\u0E2D / \u0E15\u0E48\u0E2D\u0E2D\u0E32\u0E22\u0E38** \u2014 \u0E2A\u0E31\u0E48\u0E07\u0E0B\u0E37\u0E49\u0E2D\u0E2B\u0E23\u0E37\u0E2D\u0E15\u0E48\u0E2D\u0E40\u0E27\u0E25\u0E32\u0E04\u0E35\u0E22\u0E4C"
        ].join("\n"),
        footer: { text: "YORU Automated System \u2022 Powered by Cloudflare" },
        timestamp: new Date().toISOString()
      }
    ],
    components: [
      {
        type: 1,
        components: [
          { type: 2, style: 1, label: "\u0E23\u0E35\u0E40\u0E0B\u0E47\u0E15 HWID", emoji: { name: "\u{1F504}" }, custom_id: "ticket_hwid" },
          { type: 2, style: 2, label: "\u0E40\u0E0A\u0E47\u0E04\u0E2A\u0E16\u0E32\u0E19\u0E30\u0E04\u0E35\u0E22\u0E4C", emoji: { name: "\u23F1\uFE0F" }, custom_id: "key_check_btn" }
        ]
      },
      {
        type: 1,
        components: [
          { type: 2, style: 2, label: "\u0E41\u0E08\u0E49\u0E07\u0E1B\u0E31\u0E0D\u0E2B\u0E32", emoji: { name: "\u{1F6E0}\uFE0F" }, custom_id: "ticket_support" },
          { type: 2, style: 3, label: "\u0E0B\u0E37\u0E49\u0E2D / \u0E15\u0E48\u0E2D\u0E2D\u0E32\u0E22\u0E38\u0E04\u0E35\u0E22\u0E4C", emoji: { name: "\u{1F6D2}" }, custom_id: "ticket_buy" }
        ]
      }
    ]
  };
}
__name(buildMainPanel, "buildMainPanel");
async function handleDiscordInteraction(request, env, ctx) {
  const rawBody = await request.text();
  const valid = await verifyDiscordSignature(request, rawBody, env.DISCORD_PUBLIC_KEY);
  if (!valid) {
    let aid = "-";
    try { aid = JSON.parse(rawBody).application_id || "-"; } catch { }
    console.log("[ix] 401 invalid signature app=" + aid);
    return new Response("Invalid request signature", { status: 401 });
  }
  let body;
  try {
    body = JSON.parse(rawBody);
  } catch {
    console.log("[ix] 400 bad json");
    return new Response("Bad JSON", { status: 400 });
  }
  console.log("[ix] type=" + body.type + " cid=" + (body.data?.custom_id || "-"));
  if (body.type === 1) {
    return jsonResp({ type: 1 });
  }
  if (body.type === 3) {
    const customId = body.data?.custom_id || "";
    const guildId = body.guild_id;
    const appId = body.application_id;
    const interactionToken = body.token;
    const user = body.member?.user || body.user;
    const botToken = env.DISCORD_BOT_TOKEN;
    if (!botToken || !guildId || !user) {
      return ephemeral("\u274C \u0E23\u0E30\u0E1A\u0E1A\u0E1A\u0E2D\u0E17\u0E22\u0E31\u0E07\u0E44\u0E21\u0E48\u0E44\u0E14\u0E49\u0E15\u0E31\u0E49\u0E07\u0E04\u0E48\u0E32 Token \u0E01\u0E23\u0E38\u0E13\u0E32\u0E15\u0E34\u0E14\u0E15\u0E48\u0E2D\u0E41\u0E2D\u0E14\u0E21\u0E34\u0E19");
    }
    const editReply = /* @__PURE__ */ __name((content) => fetch(`https://discord.com/api/v10/webhooks/${appId}/${interactionToken}/messages/@original`, {
      method: "PATCH",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ content })
    }).catch(() => {
    }), "editReply");
    if (customId === "key_check_btn") {
      return jsonResp({
        type: 9,
        data: {
          custom_id: "key_check_modal",
          title: "\u23F1\uFE0F \u0E40\u0E0A\u0E47\u0E01\u0E2A\u0E16\u0E32\u0E19\u0E30 & \u0E40\u0E27\u0E25\u0E32\u0E04\u0E35\u0E22\u0E4C YORU",
          components: [
            {
              type: 1,
              components: [
                {
                  type: 4,
                  custom_id: "key_input",
                  label: "\u0E01\u0E23\u0E2D\u0E01 License Key \u0E02\u0E2D\u0E07\u0E04\u0E38\u0E13",
                  style: 1,
                  placeholder: "YORU-XXXX-XXXX-XXXX",
                  required: true,
                  min_length: 3,
                  max_length: 64
                }
              ]
            }
          ]
        }
      });
    }
    if (customId === "ticket_hwid") {
      return jsonResp({
        type: 9,
        data: {
          custom_id: "hwid_reset_modal",
          title: "\u{1F504} \u0E23\u0E35\u0E40\u0E0B\u0E47\u0E15 HWID \u0E14\u0E49\u0E27\u0E22\u0E15\u0E19\u0E40\u0E2D\u0E07",
          components: [
            {
              type: 1,
              components: [
                {
                  type: 4,
                  custom_id: "hwid_key_input",
                  label: "\u0E43\u0E2A\u0E48 License Key \u0E17\u0E35\u0E48\u0E15\u0E49\u0E2D\u0E07\u0E01\u0E32\u0E23\u0E23\u0E35\u0E40\u0E0B\u0E47\u0E15",
                  style: 1,
                  placeholder: "YORU-XXXX-XXXX-XXXX",
                  required: true,
                  min_length: 3,
                  max_length: 64
                }
              ]
            }
          ]
        }
      });
    }
    if (customId === "yoru_verify") {
      const work = (async () => {
        try {
          const roles = await discordApi(botToken, `/guilds/${guildId}/roles`);
          const memberRole = Array.isArray(roles) ? roles.find((r) => r.name && r.name.includes("Member")) : null;
          if (!memberRole) {
            await editReply("\u274C \u0E44\u0E21\u0E48\u0E1E\u0E1A\u0E22\u0E28 Member \u0E01\u0E23\u0E38\u0E13\u0E32\u0E15\u0E34\u0E14\u0E15\u0E48\u0E2D\u0E41\u0E2D\u0E14\u0E21\u0E34\u0E19");
            return;
          }
          const userRoles = body.member?.roles || [];
          if (userRoles.includes(memberRole.id)) {
            await editReply("\u2705 \u0E04\u0E38\u0E13\u0E22\u0E37\u0E19\u0E22\u0E31\u0E19\u0E15\u0E31\u0E27\u0E15\u0E19\u0E40\u0E23\u0E35\u0E22\u0E1A\u0E23\u0E49\u0E2D\u0E22\u0E41\u0E25\u0E49\u0E27\u0E04\u0E23\u0E31\u0E1A");
            return;
          }
          const res = await discordApi(botToken, `/guilds/${guildId}/members/${user.id}/roles/${memberRole.id}`, "PUT");
          if (res && res.code) {
            await editReply(`\u274C \u0E43\u0E2B\u0E49\u0E22\u0E28\u0E44\u0E21\u0E48\u0E2A\u0E33\u0E40\u0E23\u0E47\u0E08 (${res.message || res.code}) \u2014 \u0E41\u0E2D\u0E14\u0E21\u0E34\u0E19\u0E15\u0E49\u0E2D\u0E07\u0E25\u0E32\u0E01\u0E22\u0E28\u0E1A\u0E2D\u0E17\u0E02\u0E36\u0E49\u0E19\u0E40\u0E2B\u0E19\u0E37\u0E2D\u0E22\u0E28 \u{1F464} Member \u0E43\u0E19 Server Settings \u2192 Roles`);
            return;
          }
          await editReply("\u2705 \u0E22\u0E37\u0E19\u0E22\u0E31\u0E19\u0E15\u0E31\u0E27\u0E15\u0E19\u0E2A\u0E33\u0E40\u0E23\u0E47\u0E08! \u0E04\u0E38\u0E13\u0E44\u0E14\u0E49\u0E23\u0E31\u0E1A\u0E22\u0E28 **\u{1F464} Member** \u0E41\u0E25\u0E49\u0E27\u0E04\u0E23\u0E31\u0E1A");
        } catch (e) {
          await editReply(`\u274C \u0E40\u0E01\u0E34\u0E14\u0E02\u0E49\u0E2D\u0E1C\u0E34\u0E14\u0E1E\u0E25\u0E32\u0E14: ${String(e?.message || e)}`);
        }
      })();
      if (ctx?.waitUntil) ctx.waitUntil(work);
      return jsonResp({ type: 5, data: { flags: 64 } });
    }
    if (TICKET_META[customId]) {
      const meta = TICKET_META[customId];
      const work = (async () => {
        try {
          const safeName = String(user.username || "user").toLowerCase().replace(/[^a-z0-9]/g, "").slice(0, 16) || "user";
          const chName = `ticket-${meta.prefix}-${safeName}`;
          const channels = await discordApi(botToken, `/guilds/${guildId}/channels`);
          if (Array.isArray(channels)) {
            const existing = channels.find((c) => c.name === chName);
            if (existing) {
              await editReply(`\u0E04\u0E38\u0E13\u0E21\u0E35\u0E2B\u0E49\u0E2D\u0E07 Ticket \u0E40\u0E1B\u0E34\u0E14\u0E2D\u0E22\u0E39\u0E48\u0E41\u0E25\u0E49\u0E27\u0E04\u0E23\u0E31\u0E1A: <#${existing.id}>`);
              return;
            }
          }
          const roles = await discordApi(botToken, `/guilds/${guildId}/roles`);
          const staffRole = Array.isArray(roles) ? roles.find((r) => r.name && r.name.includes("Staff")) : null;
          const supportCat = Array.isArray(channels) ? channels.find((c) => c.type === 4 && c.name.includes("SUPPORT")) : null;
          const overwrites = [
            { id: guildId, type: 0, deny: "1024" },
            { id: user.id, type: 1, allow: String(1024 + 2048 + 32768) }
          ];
          if (staffRole) {
            overwrites.push({ id: staffRole.id, type: 0, allow: String(1024 + 2048 + 32768 + 16) });
          }
          const ticketCh = await discordApi(botToken, `/guilds/${guildId}/channels`, "POST", {
            name: chName,
            type: 0,
            parent_id: supportCat?.id,
            permission_overwrites: overwrites
          });
          if (!ticketCh?.id) {
            await editReply(`\u274C \u0E2A\u0E23\u0E49\u0E32\u0E07\u0E2B\u0E49\u0E2D\u0E07 Ticket \u0E44\u0E21\u0E48\u0E2A\u0E33\u0E40\u0E23\u0E47\u0E08 (${ticketCh?.message || "unknown"})`);
            return;
          }
          await discordApi(botToken, `/channels/${ticketCh.id}/messages`, "POST", {
            content: `<@${user.id}>${staffRole ? ` <@&${staffRole.id}>` : ""}`,
            embeds: [
              {
                title: meta.title,
                color: 8962256,
                description: `\u0E2A\u0E27\u0E31\u0E2A\u0E14\u0E35 <@${user.id}>!

${meta.desc}`,
                footer: { text: "YORU Automated Ticket System (24/7 Cloud)" },
                timestamp: (/* @__PURE__ */ new Date()).toISOString()
              }
            ],
            components: [
              {
                type: 1,
                components: [
                  {
                    type: 2,
                    style: 4,
                    label: "\u0E1B\u0E34\u0E14 Ticket",
                    emoji: { name: "\u{1F512}" },
                    custom_id: "ticket_close"
                  }
                ]
              }
            ]
          });
          const logCh = Array.isArray(channels) ? channels.find((c) => c.name && c.name.includes("ticket-logs")) : null;
          if (logCh) {
            await discordApi(botToken, `/channels/${logCh.id}/messages`, "POST", {
              embeds: [
                {
                  title: "\u{1F4E9} \u0E40\u0E1B\u0E34\u0E14 Ticket \u0E43\u0E2B\u0E21\u0E48",
                  color: 10731148,
                  fields: [
                    { name: "\u0E1C\u0E39\u0E49\u0E43\u0E0A\u0E49", value: `<@${user.id}> (${user.username})`, inline: true },
                    { name: "\u0E1B\u0E23\u0E30\u0E40\u0E20\u0E17", value: meta.title, inline: true },
                    { name: "\u0E2B\u0E49\u0E2D\u0E07", value: `<#${ticketCh.id}>`, inline: true }
                  ],
                  timestamp: (/* @__PURE__ */ new Date()).toISOString()
                }
              ]
            });
          }
          await editReply(`\u2705 \u0E2A\u0E23\u0E49\u0E32\u0E07\u0E2B\u0E49\u0E2D\u0E07 Ticket \u0E40\u0E23\u0E35\u0E22\u0E1A\u0E23\u0E49\u0E2D\u0E22\u0E41\u0E25\u0E49\u0E27\u0E04\u0E23\u0E31\u0E1A: <#${ticketCh.id}>`);
        } catch (e) {
          await editReply(`\u274C \u0E40\u0E01\u0E34\u0E14\u0E02\u0E49\u0E2D\u0E1C\u0E34\u0E14\u0E1E\u0E25\u0E32\u0E14: ${String(e?.message || e)}`);
        }
      })();
      if (ctx?.waitUntil) ctx.waitUntil(work);
      return jsonResp({ type: 5, data: { flags: 64 } });
    }
    if (customId === "ticket_close") {
      const chId = body.channel_id;
      const chName = body.channel?.name || chId;
      const closeWork = (async () => {
        const channels = await discordApi(botToken, `/guilds/${guildId}/channels`);
        const logCh = Array.isArray(channels) ? channels.find((c) => c.name && c.name.includes("ticket-logs")) : null;
        if (logCh) {
          await discordApi(botToken, `/channels/${logCh.id}/messages`, "POST", {
            embeds: [
              {
                title: "\u{1F512} \u0E1B\u0E34\u0E14 Ticket \u0E41\u0E25\u0E49\u0E27",
                color: 12542314,
                fields: [
                  { name: "\u0E2B\u0E49\u0E2D\u0E07", value: `#${chName}`, inline: true },
                  { name: "\u0E1B\u0E34\u0E14\u0E42\u0E14\u0E22", value: `<@${user.id}>`, inline: true }
                ],
                timestamp: (/* @__PURE__ */ new Date()).toISOString()
              }
            ]
          });
        }
        await new Promise((r) => setTimeout(r, 2500));
        await discordApi(botToken, `/channels/${chId}`, "DELETE");
      })();
      if (ctx?.waitUntil) ctx.waitUntil(closeWork);
      return jsonResp({ type: 4, data: { content: "\u{1F512} \u0E01\u0E33\u0E25\u0E31\u0E07\u0E1B\u0E34\u0E14\u0E41\u0E25\u0E30\u0E25\u0E1A\u0E2B\u0E49\u0E2D\u0E07 Ticket \u0E43\u0E19 2 \u0E27\u0E34\u0E19\u0E32\u0E17\u0E35..." } });
    }
  }
  if (body.type === 5 && body.data?.custom_id === "hwid_reset_modal") {
    const rawKey = body.data?.components?.[0]?.components?.[0]?.value || "";
    const code = String(rawKey).trim().toUpperCase();
    const who = body.member?.user || body.user;
    if (!code) return ephemeral("❌ กรุณากรอกคีย์ให้ถูกต้อง");
    if (!env.DB) return ephemeral("❌ ระบบฐานข้อมูลไม่พร้อมใช้งาน");
    const row = await env.DB.prepare(
      "SELECT key_code, status, hwid FROM keys WHERE key_code = ?"
    ).bind(code).first();
    if (!row) {
      return ephemeral(`❌ ไม่พบคีย์ \`${code}\` ในระบบ กรุณาตรวจสอบอีกครั้งครับ`);
    }
    if (row.status === "revoked") {
      return ephemeral("❌ คีย์นี้ถูกระงับ/แบน ไม่สามารถรีเซ็ตได้ กรุณาติดต่อแอดมิน");
    }
    if (!row.hwid) {
      return ephemeral("ℹ️ คีย์นี้ยังไม่ได้ล็อกเครื่องอยู่แล้ว นำไปเปิดใช้บนเครื่องใหม่ได้เลยครับ");
    }
    const now = Math.floor(Date.now() / 1e3);
    const COOLDOWN = 24 * 60 * 60;
    const last = await env.DB.prepare(
      "SELECT ts FROM audit_logs WHERE key_code = ? AND action = 'self_reset_hwid' ORDER BY id DESC LIMIT 1"
    ).bind(code).first();
    if (last && last.ts && now - last.ts < COOLDOWN) {
      const waitHrs = Math.ceil((COOLDOWN - (now - last.ts)) / 3600);
      return ephemeral(`⏳ รีเซ็ต HWID ได้วันละ 1 ครั้ง กรุณารออีกประมาณ ${waitHrs} ชั่วโมงครับ`);
    }
    const hadPrefix = String(row.hwid).slice(0, 12);
    await env.DB.prepare("UPDATE keys SET hwid = NULL WHERE key_code = ?").bind(code).run();
    await env.DB.prepare(
      "INSERT INTO audit_logs (ts, key_code, hwid, ip, action, detail) VALUES (?, ?, ?, ?, ?, ?)"
    ).bind(now, code, null, null, "self_reset_hwid", `discord:${who?.id || "?"} (${who?.username || "?"})`).run();
    const botToken2 = env.DISCORD_BOT_TOKEN;
    const guildId2 = body.guild_id;
    if (botToken2 && guildId2) {
      const logWork = (async () => {
        try {
          const channels = await discordApi(botToken2, `/guilds/${guildId2}/channels`);
          const logCh = Array.isArray(channels) ? channels.find((c) => c.name && c.name.includes("ticket-logs")) : null;
          if (logCh) {
            await discordApi(botToken2, `/channels/${logCh.id}/messages`, "POST", {
              embeds: [
                {
                  title: "🔄 บันทึก: รีเซ็ต HWID (Self-Service)",
                  color: 6765239,
                  description: `<@${who?.id || "?"}> รีเซ็ต HWID ด้วยตนเองผ่าน Discord`,
                  fields: [
                    { name: "👤 ผู้ใช้", value: `<@${who?.id || "?"}>\n\`${who?.username || "?"}\` • \`${who?.id || "?"}\``, inline: true },
                    { name: "🔑 คีย์", value: `\`${code}\``, inline: true },
                    { name: "💻 เครื่องเดิม", value: `\`${hadPrefix}…\``, inline: true }
                  ],
                  footer: { text: "YORU • Audit Log" },
                  timestamp: new Date().toISOString()
                }
              ]
            });
          }
        } catch {
        }
      })();
      if (ctx?.waitUntil) ctx.waitUntil(logWork);
    }
    return jsonResp({
      type: 4,
      data: {
        flags: 64,
        embeds: [
          {
            title: "✅ รีเซ็ต HWID สำเร็จแล้ว",
            color: 5763719,
            description: "ปลดการผูกเครื่องเดิมเรียบร้อย — คุณสามารถนำคีย์ไปเปิดใช้บนเครื่องใหม่ได้ทันที",
            fields: [
              { name: "🔑 คีย์", value: `\`${code}\``, inline: true },
              { name: "💻 เครื่องเดิม", value: `\`${hadPrefix}…\``, inline: true },
              { name: "📋 ขั้นตอนถัดไป", value: "เปิดโปรแกรมบนเครื่องใหม่ → กด **Activate** ด้วยคีย์เดิมได้เลยครับ", inline: false }
            ],
            footer: { text: "YORU • Self-Service HWID Reset (รีเซ็ตได้วันละ 1 ครั้ง)" },
            timestamp: new Date().toISOString()
          }
        ]
      }
    });
  }
  if (body.type === 5 && body.data?.custom_id === "key_check_modal") {
    const rawKey = body.data?.components?.[0]?.components?.[0]?.value || "";
    const code = String(rawKey).trim().toUpperCase();
    if (!code) return ephemeral("\u274C \u0E01\u0E23\u0E38\u0E13\u0E32\u0E01\u0E23\u0E2D\u0E01\u0E04\u0E35\u0E22\u0E4C\u0E43\u0E2B\u0E49\u0E16\u0E39\u0E01\u0E15\u0E49\u0E2D\u0E07");
    if (!env.DB) return ephemeral("\u274C \u0E23\u0E30\u0E1A\u0E1A\u0E10\u0E32\u0E19\u0E02\u0E49\u0E2D\u0E21\u0E39\u0E25\u0E44\u0E21\u0E48\u0E1E\u0E23\u0E49\u0E2D\u0E21\u0E43\u0E0A\u0E49\u0E07\u0E32\u0E19");
    const row = await env.DB.prepare(
      "SELECT key_code, plan, status, hwid, activated_at, expires_at, bonus_seconds, ban_reason FROM keys WHERE key_code = ?"
    ).bind(code).first();
    if (!row) {
      return jsonResp({
        type: 4,
        data: {
          flags: 64,
          embeds: [
            {
              title: "\u274C \u0E44\u0E21\u0E48\u0E1E\u0E1A\u0E04\u0E35\u0E22\u0E4C\u0E43\u0E19\u0E23\u0E30\u0E1A\u0E1A",
              color: 12542314,
              description: `\u0E44\u0E21\u0E48\u0E1E\u0E1A\u0E04\u0E35\u0E22\u0E4C \`${code}\` \u0E01\u0E23\u0E38\u0E13\u0E32\u0E15\u0E23\u0E27\u0E08\u0E2A\u0E2D\u0E1A\u0E15\u0E31\u0E27\u0E2D\u0E31\u0E01\u0E29\u0E23\u0E2D\u0E35\u0E01\u0E04\u0E23\u0E31\u0E49\u0E07`
            }
          ]
        }
      });
    }
    const now = Math.floor(Date.now() / 1e3);
    const bonusSec = Number(row.bonus_seconds || 0);
    const bonusText = bonusSec > 0 ? ` (+${bonusSec >= 86400 && bonusSec % 86400 === 0 ? `${bonusSec / 86400}d` : `${Math.round(bonusSec / 3600)}h`})` : "";
    let statusText = "\u{1F7E2} \u0E01\u0E33\u0E25\u0E31\u0E07\u0E43\u0E0A\u0E49\u0E07\u0E32\u0E19";
    let color = 10731148;
    let timeText = "-";
    if (row.status === "revoked") {
      statusText = `\u{1F534} \u0E16\u0E39\u0E01\u0E23\u0E30\u0E07\u0E31\u0E1A (${row.ban_reason || "\u0E42\u0E14\u0E22\u0E41\u0E2D\u0E14\u0E21\u0E34\u0E19"})`;
      color = 12542314;
      timeText = "\u0E44\u0E21\u0E48\u0E2A\u0E32\u0E21\u0E32\u0E23\u0E16\u0E43\u0E0A\u0E49\u0E07\u0E32\u0E19\u0E44\u0E14\u0E49";
    } else if (!row.activated_at) {
      statusText = "\u{1F7E1} \u0E22\u0E31\u0E07\u0E44\u0E21\u0E48\u0E40\u0E1B\u0E34\u0E14\u0E43\u0E0A\u0E49\u0E07\u0E32\u0E19 (\u0E22\u0E31\u0E07\u0E44\u0E21\u0E48\u0E40\u0E23\u0E34\u0E48\u0E21\u0E19\u0E31\u0E1A\u0E40\u0E27\u0E25\u0E32)";
      color = 8962256;
      timeText = `\u0E41\u0E1E\u0E47\u0E01\u0E40\u0E01\u0E08 ${row.plan}${bonusText} (\u0E40\u0E23\u0E34\u0E48\u0E21\u0E19\u0E31\u0E1A\u0E40\u0E21\u0E37\u0E48\u0E2D\u0E25\u0E47\u0E2D\u0E01\u0E2D\u0E34\u0E19\u0E04\u0E23\u0E31\u0E49\u0E07\u0E41\u0E23\u0E01)`;
    } else if (String(row.plan).toLowerCase() === "lifetime") {
      timeText = "\u267E\uFE0F Lifetime (\u0E16\u0E32\u0E27\u0E23)";
    } else if (row.expires_at && now >= row.expires_at) {
      statusText = "\u{1F534} \u0E2B\u0E21\u0E14\u0E2D\u0E32\u0E22\u0E38\u0E41\u0E25\u0E49\u0E27";
      color = 12542314;
      timeText = "\u0E2B\u0E21\u0E14\u0E40\u0E27\u0E25\u0E32\u0E41\u0E25\u0E49\u0E27";
    } else if (row.expires_at) {
      const rem = row.expires_at - now;
      const d = Math.floor(rem / 86400);
      const h = Math.floor(rem % 86400 / 3600);
      const m = Math.floor(rem % 3600 / 60);
      timeText = d > 0 ? `\u0E40\u0E2B\u0E25\u0E37\u0E2D ${d} \u0E27\u0E31\u0E19 ${h} \u0E0A\u0E21. ${m} \u0E19\u0E32\u0E17\u0E35` : h > 0 ? `\u0E40\u0E2B\u0E25\u0E37\u0E2D ${h} \u0E0A\u0E21. ${m} \u0E19\u0E32\u0E17\u0E35` : `\u0E40\u0E2B\u0E25\u0E37\u0E2D ${Math.max(1, m)} \u0E19\u0E32\u0E17\u0E35`;
    }
    const hwidText = row.hwid ? `\u{1F512} \u0E25\u0E47\u0E2D\u0E01\u0E40\u0E04\u0E23\u0E37\u0E48\u0E2D\u0E07\u0E41\u0E25\u0E49\u0E27 (\`${String(row.hwid).slice(0, 12)}\u2026\`)` : "\u{1F513} \u0E22\u0E31\u0E07\u0E44\u0E21\u0E48\u0E25\u0E47\u0E2D\u0E01\u0E40\u0E04\u0E23\u0E37\u0E48\u0E2D\u0E07";
    return jsonResp({
      type: 4,
      data: {
        flags: 64,
        embeds: [
          {
            title: "\u23F1\uFE0F \u0E02\u0E49\u0E2D\u0E21\u0E39\u0E25 License Key \u0E02\u0E2D\u0E07\u0E04\u0E38\u0E13",
            color,
            fields: [
              { name: "\u{1F511} \u0E04\u0E35\u0E22\u0E4C", value: `\`${row.key_code}\``, inline: true },
              { name: "\u{1F4E6} \u0E41\u0E1E\u0E47\u0E01\u0E40\u0E01\u0E08", value: `\`${row.plan}${bonusText}\``, inline: true },
              { name: "\u{1F4CC} \u0E2A\u0E16\u0E32\u0E19\u0E30", value: statusText, inline: false },
              { name: "\u23F3 \u0E40\u0E27\u0E25\u0E32\u0E04\u0E07\u0E40\u0E2B\u0E25\u0E37\u0E2D", value: timeText, inline: true },
              { name: "\u{1F4BB} \u0E2A\u0E16\u0E32\u0E19\u0E30 HWID", value: hwidText, inline: true }
            ],
            footer: { text: "YORU Key Checker \u2022 \u0E02\u0E49\u0E2D\u0E04\u0E27\u0E32\u0E21\u0E19\u0E35\u0E49\u0E40\u0E2B\u0E47\u0E19\u0E40\u0E09\u0E1E\u0E32\u0E30\u0E04\u0E38\u0E13\u0E04\u0E19\u0E40\u0E14\u0E35\u0E22\u0E27" },
            timestamp: (/* @__PURE__ */ new Date()).toISOString()
          }
        ]
      }
    });
  }
  return ephemeral("Unknown interaction");
}
__name(handleDiscordInteraction, "handleDiscordInteraction");

// src/worker.mjs
function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store"
    }
  });
}
__name(json, "json");
async function readJson(request, maxBytes = 2 * 1024 * 1024) {
  const contentLength = Number(request.headers.get("content-length") || 0);
  if (contentLength > maxBytes) {
    throw new Error("body_too_large");
  }
  const text = await request.text();
  if (!text) return {};
  if (text.length > maxBytes) {
    throw new Error("body_too_large");
  }
  try {
    return JSON.parse(text);
  } catch {
    throw new Error("invalid_json");
  }
}
__name(readJson, "readJson");
var worker_default = {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);
    if (request.method === "POST" && url.pathname === "/api/discord/interactions") {
      return handleDiscordInteraction(request, env, ctx);
    }
    const ip = (request.headers.get("cf-connecting-ip") || request.headers.get("x-forwarded-for") || "").split(",")[0].trim();
    if (request.method === "GET" && url.pathname === "/health") {
      return json({ ok: true, runtime: "cloudflare-workers" });
    }
    if (request.method === "GET" && (url.pathname === "/admin" || url.pathname === "/admin/")) {
      return new Response(ADMIN_HTML, {
        status: 200,
        headers: {
          "Content-Type": "text/html; charset=utf-8",
          "Cache-Control": "no-store"
        }
      });
    }
    const db = new D1LicenseDb(env.DB, {
      webhookUrl: env.DISCORD_LOG_WEBHOOK || "",
      waitUntil: ctx && typeof ctx.waitUntil === "function" ? ctx.waitUntil.bind(ctx) : null
    });
    try {
      if (request.method === "GET" && url.pathname === "/api/v1/version") {
        const latest = await db.getLatestRelease();
        if (!latest) {
          return json({
            version: "0.3.0",
            min_version: "0.3.0",
            sha256: "",
            download_url: "",
            notes: ""
          });
        }
        return json(latest);
      }
      if (request.method === "GET" && url.pathname.startsWith("/api/v1/download/")) {
        const ver = url.pathname.slice("/api/v1/download/".length).trim();
        if (!/^[0-9]+\.[0-9]+\.[0-9]+$/.test(ver)) {
          return json({ ok: false, reason: "invalid_version" }, 400);
        }
        const token = env.GITHUB_TOKEN || "";
        const repo = env.GITHUB_RELEASES_REPO || "rlrclt/pb-native-releases";
        const ghHeaders = {
          "User-Agent": "pb-license-server",
          Accept: "application/vnd.github+json",
          ...token ? { Authorization: `Bearer ${token}` } : {}
        };
        const relRes = await fetch(`https://api.github.com/repos/${repo}/releases/tags/v${ver}`, {
          headers: ghHeaders
        });
        if (!relRes.ok) {
          return json({ ok: false, reason: "release_not_found" }, 404);
        }
        const relJson = await relRes.json();
        const asset = (relJson.assets || []).find((a) => a.name === "pb-native.exe") || (relJson.assets || [])[0];
        if (!asset?.url) {
          return json({ ok: false, reason: "asset_not_found" }, 404);
        }
        const binRes = await fetch(asset.url, {
          headers: {
            "User-Agent": "pb-license-server",
            Accept: "application/octet-stream",
            ...token ? { Authorization: `Bearer ${token}` } : {}
          },
          redirect: "follow"
        });
        if (!binRes.ok) {
          return json({ ok: false, reason: "asset_download_failed" }, 502);
        }
        return new Response(binRes.body, {
          status: 200,
          headers: {
            "Content-Type": "application/octet-stream",
            "Content-Disposition": `attachment; filename="pb-native-${ver}.exe"`,
            "Cache-Control": "no-store"
          }
        });
      }
      if (request.method === "POST" && url.pathname === "/api/v1/activate") {
        const body = await readJson(request, 64 * 1024);
        const result = await db.activateKey(body.key, body.hwid, ip, body.game || "");
        if (!result.ok) {
          return json(result, result.status || 403);
        }
        if (!env.ED25519_PRIVATE_KEY_PEM) {
          return json({ ok: false, reason: "server_key_not_configured" }, 500);
        }
        const privateKey = await importEd25519PrivateKey(env.ED25519_PRIVATE_KEY_PEM);
        const tokenObj = {
          key: result.key_code,
          hwid: String(body.hwid || "").trim(),
          plan: result.plan,
          expires_at: result.expires_at,
          issued_at: result.server_time
        };
        const signed = await signJsonPayload(privateKey, tokenObj);
        const game = result.game || "shootingpoint";
        const bundle = await db.getBundles(game);
        return json({
          ok: true,
          plan: result.plan,
          game,
          url: (GAMES[game] || GAMES.shootingpoint).url,
          expires_at: result.expires_at,
          server_time: result.server_time,
          token_payload_b64: signed.payload_b64,
          token_sig_b64: signed.sig_b64,
          bundle
        });
      }
      if (request.method === "POST" && url.pathname === "/api/v1/heartbeat") {
        const body = await readJson(request, 64 * 1024);
        const result = await db.heartbeatKey(body.key, body.hwid, ip);
        return json(result, result.ok ? 200 : 403);
      }
      /* client refused play because the game's guard bundle changed */
      if (request.method === "POST" && url.pathname === "/api/v1/guard-report") {
        const body = await readJson(request, 16 * 1024);
        const detail = `guard changed: ${body.guard_file || "?"} sha=${String(body.guard_sha256 || "").slice(0, 16)} app=${body.app_version || "?"}`;
        /* dedicated admin channel when configured, otherwise the normal log channel */
        await db.log(body.key, body.hwid, ip, "guard_changed", detail, env.DISCORD_GUARD_WEBHOOK);
        return json({ ok: true });
      }
      if (url.pathname.startsWith("/api/admin/")) {
        const adminKey = env.PB_ADMIN_KEY;
        const provided = request.headers.get("x-admin-key") || "";
        if (!adminKey || !timingSafeEqualStr(provided, adminKey)) {
          return json({ ok: false, reason: "unauthorized" }, 401);
        }
        if (request.method === "GET" && url.pathname === "/api/admin/keys") {
          return json({ ok: true, keys: await db.listKeys() });
        }
        if (request.method === "POST" && url.pathname === "/api/admin/keys/generate") {
          const body = await readJson(request, 64 * 1024);
          const keys = await db.generateKeys(
            body.plan || "7d",
            body.count || 1,
            body.note || "",
            body.custom_key || "",
            body.game || "shootingpoint"
          );
          return json({ ok: true, keys });
        }
        if (request.method === "POST" && url.pathname === "/api/admin/keys/revoke") {
          const body = await readJson(request, 64 * 1024);
          const changed = await db.revokeKey(body.key, body.reason);
          return json({ ok: true, changed });
        }
        if (request.method === "POST" && url.pathname === "/api/admin/keys/unban") {
          const body = await readJson(request, 64 * 1024);
          const changed = await db.unbanKey(body.key);
          return json({ ok: true, changed });
        }
        if (request.method === "POST" && url.pathname === "/api/admin/keys/reset-hwid") {
          const body = await readJson(request, 64 * 1024);
          const changed = await db.resetHwid(body.key);
          return json({ ok: true, changed });
        }
        if (request.method === "POST" && url.pathname === "/api/admin/keys/extend") {
          const body = await readJson(request, 64 * 1024);
          const res = await db.extendKey(body.key, body.days);
          return json({ ok: true, ...res });
        }
        if (request.method === "GET" && url.pathname === "/api/admin/logs") {
          const limit = Number(url.searchParams.get("limit") || 100);
          return json({ ok: true, logs: await db.listAuditLogs(limit) });
        }
        if (request.method === "GET" && url.pathname === "/api/admin/bundles") {
          const g = url.searchParams.get("game") || "shootingpoint";
          const bundles = await db.getBundles(g);
          const summary = Object.fromEntries(
            Object.entries(bundles).map(([k, v]) => [k, v.length])
          );
          return json({ ok: true, game: g, summary });
        }
        if (request.method === "POST" && url.pathname === "/api/admin/bundles") {
          const body = await readJson(request, 2 * 1024 * 1024);
          const game = body.game || "shootingpoint";
          const updated = await db.setBundles(body.bundles || body, game);
          return json({ ok: true, game, updated });
        }
        if (request.method === "GET" && url.pathname === "/api/admin/releases") {
          return json({ ok: true, releases: await db.listReleases() });
        }
        if (request.method === "POST" && url.pathname === "/api/admin/releases") {
          const body = await readJson(request, 64 * 1024);
          const version = String(body.version || "").trim();
          const min_version = body.min_version ? String(body.min_version).trim() : body.force ? version : "0.0.0";
          await db.setRelease({ ...body, version, min_version });
          return json({ ok: true });
        }
        if (request.method === "POST" && url.pathname === "/api/admin/discord/setup-panel") {
          const body = await readJson(request, 64 * 1024);
          const channelId = String(body.channel_id || "").trim();
          const botToken = env.DISCORD_BOT_TOKEN;
          if (!channelId) return json({ ok: false, reason: "missing_channel_id" }, 400);
          if (!botToken) return json({ ok: false, reason: "no_bot_token" }, 400);
          const res = await discordApi(botToken, `/channels/${channelId}/messages`, "POST", buildMainPanel());
          if (res && res.code) return json({ ok: false, reason: res.message || res.code }, 400);
          return json({ ok: true, message_id: res?.id || null });
        }
      }
      return json({ ok: false, reason: "not_found" }, 404);
    } catch (err) {
      return json({ ok: false, reason: err?.message || "bad_request" }, 400);
    }
  }
};
export {
  worker_default as default
};
//# sourceMappingURL=worker.js.map

