'use strict';
// GM Control Panel (PB-Webproject), system-console layout: shell (status bar, side menu, router), shared helpers and widgets.
// Sections and their pages are listed in SECTIONS; the page code lives in pages-players.js, pages-care.js, pages-game.js.
// API: game-server/src/gm/server.ts. Game art: art.js; ranks: ranks.js.
(() => {
  // [RECRIADO] Keep GM APIs alongside core.js on both :8095/ and /gmpanel/.
  const apiBase = new URL('.', document.currentScript.src);
  const R = window.PBRanks;
  const A = window.PBArt;
  const $ = (selector, root = document) => root.querySelector(selector);
  const $$ = (selector, root = document) => Array.from(root.querySelectorAll(selector));
  const view = $('#view');
  const state = {
    me: null,
    rankInfo: { valid: R.list.map(rank => rank.id), exp: {} },
    timers: [],
    cleanups: [],
    statusTimer: null,
    status: null,
    onlineCount: 0,
    playerQuery: { q: '', filter: 'all', page: 0 },
    player: null,
    playerTab: 'overview',
    classes: null
  };

  // ------------------------------------------------------------------ helpers

  const esc = value => String(value ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const fmt = value => Number(value || 0).toLocaleString('en-US');
  const pad2 = n => String(n).padStart(2, '0');
  // the API sends ISO instants; the panel shows them in this computer's time
  const dt = value => {
    if (!value) return '';
    const d = new Date(value);
    return Number.isNaN(d.getTime()) ? String(value) : `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())} ${pad2(d.getHours())}:${pad2(d.getMinutes())}`;
  };
  const toLocalInput = value => {
    if (!value) return '';
    const d = new Date(value);
    return Number.isNaN(d.getTime()) ? '' : `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())}T${pad2(d.getHours())}:${pad2(d.getMinutes())}`;
  };
  const fromLocalInput = value => (value ? new Date(value).toISOString() : '');
  const nowLocal = (plusDays = 0) => toLocalInput(new Date(Date.now() + plusDays * 86400e3).toISOString());
  const debounce = (fn, ms) => { let t; return (...args) => { clearTimeout(t); t = setTimeout(() => fn(...args), ms); }; };

  async function api(path, options = {}) {
    const init = { method: options.method || 'GET', headers: {}, credentials: 'same-origin' };
    if (options.body !== undefined) {
      init.headers['Content-Type'] = 'application/json';
      init.body = JSON.stringify(options.body);
    }
    if (init.method !== 'GET') init.headers['X-GM-Panel'] = '1';
    let response;
    try { response = await fetch(new URL(path.replace(/^\//, ''), apiBase), init); } catch (e) { throw new Error('ติดต่อเซิร์ฟเวอร์ไม่ได้ — เซิร์ฟเวอร์ปิดอยู่หรือเปล่า?'); }
    let data = null;
    try { data = await response.json(); } catch (e) { /* empty body */ }
    if (response.status === 401 && path !== '/api/login') {
      showLogin();
      throw new Error('กรุณาเข้าสู่ระบบอีกครั้ง');
    }
    if (!response.ok) throw new Error((data && data.error) || `ทำรายการไม่สำเร็จ (${response.status})`);
    return data;
  }

  function toast(message, bad = false) {
    const el = document.createElement('div');
    el.className = 'toast' + (bad ? ' bad' : '');
    el.innerHTML = `${icon(bad ? 'alert' : 'check')}<span>${esc(message)}</span>`;
    el.firstChild.style.color = bad ? 'var(--red)' : 'var(--green)';
    $('#toasts').appendChild(el);
    setTimeout(() => el.remove(), bad ? 8000 : 4500);
  }

  // Runs one panel action with a disabled button, a toast and an optional refresh.
  async function act(button, request, after) {
    if (button) button.disabled = true;
    try {
      const result = await request();
      toast((result && result.message) || 'เรียบร้อย');
      if (after) await after(result);
      return result;
    } catch (e) {
      toast(e.message, true);
      return null;
    } finally {
      if (button && button.isConnected) button.disabled = false;
    }
  }

  function closeOnEscape(close) {
    const onKey = e => { if (e.key === 'Escape') close(null); };
    document.addEventListener('keydown', onKey);
    return () => document.removeEventListener('keydown', onKey);
  }

  // Confirm / prompt dialog. `html` adds trusted markup, `cancel: false` makes it a notice.
  function modal({ title, text = '', html = '', ok = 'ตกลง', danger = false, input = null, cancel = true }) {
    return new Promise(resolve => {
      const root = $('#modalRoot');
      const field = !input ? '' : input.type === 'textarea'
        ? `<textarea data-in maxlength="${input.max || 200}" placeholder="${esc(input.placeholder || '')}">${esc(input.value || '')}</textarea>`
        : `<input data-in type="${input.type || 'text'}" value="${esc(input.value ?? '')}" ${input.min != null ? `min="${input.min}"` : ''} ${input.max != null ? `max="${input.max}"` : ''} placeholder="${esc(input.placeholder || '')}">`;
      root.innerHTML = `<div class="modal-back"><form class="modal" role="dialog" aria-modal="true">
        <h3>${esc(title)}</h3>${text ? `<p>${esc(text)}</p>` : ''}${html}${field}
        <div class="row">${cancel ? '<button type="button" class="btn plain" data-no>ยกเลิก</button>' : ''}
        <button type="submit" class="btn ${danger ? 'bad solid' : 'go'}">${esc(ok)}</button></div></form></div>`;
      const form = $('form', root);
      const inputEl = $('[data-in]', root);
      let unbind = () => {};
      const close = value => { root.innerHTML = ''; unbind(); resolve(value); };
      unbind = closeOnEscape(close);
      if ($('[data-no]', root)) $('[data-no]', root).onclick = () => close(null);
      $('.modal-back', root).onclick = e => { if (e.target.classList.contains('modal-back')) close(null); };
      form.onclick = e => { const copy = e.target.closest('[data-copy]'); if (copy) copyText(copy.dataset.copy); };
      form.onsubmit = e => { e.preventDefault(); close(inputEl ? inputEl.value : true); };
      (inputEl || $('button[type=submit]', root)).focus();
      if (inputEl && inputEl.select) inputEl.select();
    });
  }

  // Dialog with a real form: `setup(form, close)` wires dynamic parts, `onSubmit(form)` returns false to stay open.
  // Enter inside a text box never submits it (the item / player pickers live in these forms).
  function formModal({ title, html, ok = 'บันทึก', danger = false, setup, onSubmit, okHidden = false }) {
    return new Promise(resolve => {
      const root = $('#modalRoot');
      root.innerHTML = `<div class="modal-back"><form class="modal wide" role="dialog" aria-modal="true"><h3>${esc(title)}</h3><div class="modal-body">${html}</div>
        <div class="row"><button type="button" class="btn plain" data-no>${okHidden ? 'ปิด' : 'ยกเลิก'}</button>${okHidden ? '' : `<button type="submit" class="btn ${danger ? 'bad solid' : 'go'}">${esc(ok)}</button>`}</div></form></div>`;
      const form = $('form', root);
      let unbind = () => {};
      const close = value => { root.innerHTML = ''; unbind(); resolve(value); };
      unbind = closeOnEscape(close);
      $('[data-no]', root).onclick = () => close(null);
      $('.modal-back', root).onclick = e => { if (e.target.classList.contains('modal-back')) close(null); };
      form.addEventListener('keydown', e => { if (e.key === 'Enter' && e.target.matches('input')) e.preventDefault(); });
      form.onsubmit = async e => {
        e.preventDefault();
        if (okHidden) return;
        const button = $('button[type=submit]', form);
        button.disabled = true;
        try { const result = await onSubmit(form); if (result !== false) close(result === undefined ? true : result); }
        catch (err) { toast(err.message, true); }
        finally { if (button.isConnected) button.disabled = false; }
      };
      if (setup) setup(form, close);
      const first = $('input:not([type=hidden]):not([type=checkbox]),select,textarea', form);
      if (first) first.focus();
    });
  }

  async function copyText(text) {
    try { await navigator.clipboard.writeText(text); toast('คัดลอกแล้ว'); } catch (e) { toast('คัดลอกไม่ได้ — เลือกข้อความแล้วกด Ctrl+C', true); }
  }

  function every(ms, fn) {
    const id = setInterval(() => { if (!document.hidden) fn(); }, ms);
    state.timers.push(id);
  }

  const busyTyping = () => {
    const focus = document.activeElement;
    return !!$('#modalRoot').firstChild || (focus && view.contains(focus) && /^(INPUT|SELECT|TEXTAREA)$/.test(focus.tagName));
  };

  // ------------------------------------------------------------------ icons and building blocks

  const UI = {
    code: 'm8 4-7 8 7 8 2-2-5-6 5-6zm8 0-2 2 5 6-5 6 2 2 7-8z',
    home: 'M12 3 2 12h3v8h6v-6h2v6h6v-8h3z',
    players: 'M16 11a4 4 0 1 0-4-4 4 4 0 0 0 4 4zm-8 0a3 3 0 1 0-3-3 3 3 0 0 0 3 3zm0 2c-2.7 0-8 1.3-8 4v3h6v-3c0-1 .4-2.2 1.9-3.2A12 12 0 0 0 8 13zm8 0c-2.7 0-8 1.3-8 4v3h16v-3c0-2.7-5.3-4-8-4z',
    user: 'M12 12a4 4 0 1 0-4-4 4 4 0 0 0 4 4zm0 2c-3 0-8 1.5-8 4.5V21h16v-2.5C20 15.5 15 14 12 14z',
    userPlus: 'M15 12a4 4 0 1 0-4-4 4 4 0 0 0 4 4zm-9-2V7H4v3H1v2h3v3h2v-3h3v-2zm9 4c-2.7 0-8 1.3-8 4v2h16v-2c0-2.7-5.3-4-8-4z',
    trophy: 'M7 3h10v2h4v3a5 5 0 0 1-4.6 5A5 5 0 0 1 13 16.9V19h4v2H7v-2h4v-2.1A5 5 0 0 1 7.6 13 5 5 0 0 1 3 8V5h4zm10 4v4a3 3 0 0 0 2-3V7zM5 7v1a3 3 0 0 0 2 3V7z',
    gift: 'M20 7h-3.2A3 3 0 0 0 12 3.8 3 3 0 0 0 7.2 7H4v5h1v9h14v-9h1zm-6-2a1 1 0 1 1-1 1 1 1 0 0 1 1-1zm-4 0a1 1 0 1 1-1 1 1 1 0 0 1 1-1zm1 14H7v-7h4zm0-9H6V9h5zm6 9h-4v-7h4zm1-9h-5V9h5z',
    battle: 'M7 6h10a5 5 0 0 1 4.9 6l-1.1 5a2.5 2.5 0 0 1-4.3 1.1L14 15h-4l-2.5 3.1A2.5 2.5 0 0 1 3.2 17l-1.1-5A5 5 0 0 1 7 6zm1 3v2H6v2h2v2h2v-2h2v-2h-2V9zm8 1a1 1 0 1 0 1 1 1 1 0 0 0-1-1zm2 2a1 1 0 1 0 1 1 1 1 0 0 0-1-1z',
    megaphone: 'M18 3 6 8H3v8h3l2 5h3l-2-5 9 5zm2 6v6a3 3 0 0 0 0-6z',
    ban: 'M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20zm0 2a8 8 0 0 1 6.3 12.9L7.1 5.7A8 8 0 0 1 12 4zM5.7 7.1l11.2 11.2A8 8 0 0 1 5.7 7.1z',
    flag: 'M5 2h2v1h12l-2 5 2 5H7v9H5zm2 3v6h9l-1.2-3L16 5z',
    bug: 'M20 8h-2.8a6 6 0 0 0-1.8-2l1.6-1.6L15.6 3l-2.2 2.2a6 6 0 0 0-2.8 0L8.4 3 7 4.4 8.6 6a6 6 0 0 0-1.8 2H4v2h2.1a6 6 0 0 0 0 2H4v2h2.8a6 6 0 0 0 10.4 0H20v-2h-2.1a6 6 0 0 0 0-2H20zm-6 8h-4v-2h4zm0-4h-4v-2h4z',
    shop: 'M4 4h16l1 5a3 3 0 0 1-2 2.8V20H5v-8.2A3 3 0 0 1 3 9zm2 8v6h12v-6a3 3 0 0 1-2-1 3 3 0 0 1-4 0 3 3 0 0 1-4 0 3 3 0 0 1-2 1zm10 2h-3v4h3z',
    ticket: 'M3 6h18v4a2 2 0 0 0 0 4v4H3v-4a2 2 0 0 0 0-4zm6 2v2h2V8zm0 4v2h2v-2zm4-4v8h2V8z',
    calendar: 'M7 2v2H5a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V6a2 2 0 0 0-2-2h-2V2h-2v2H9V2zM5 9h14v10H5z',
    star: 'm12 2 3 6.5 7 .8-5.2 4.8 1.5 7L12 17.6 5.7 21.1l1.5-7L2 9.3l7-.8z',
    server: 'M3 4h18v6H3zm2 2v2h2V6zm-2 8h18v6H3zm2 2v2h2v-2zm12-10v2h2V6zm0 10v2h2v-2z',
    gear: 'M12 8.5a3.5 3.5 0 1 0 0 7 3.5 3.5 0 0 0 0-7zm8.9 4.9.1-1.4-.1-1.4 2-1.5-2-3.5-2.4.9a8 8 0 0 0-2.4-1.4L15.5 2h-7l-.6 2.6a8 8 0 0 0-2.4 1.4l-2.4-.9-2 3.5 2 1.5-.1 1.4.1 1.4-2 1.5 2 3.5 2.4-.9a8 8 0 0 0 2.4 1.4l.6 2.6h7l.6-2.6a8 8 0 0 0 2.4-1.4l2.4.9 2-3.5zM12 17a5 5 0 1 1 0-10 5 5 0 0 1 0 10z',
    history: 'M13 3a9 9 0 0 0-9 9H1l4 4 4-4H6a7 7 0 1 1 2 5l-1.4 1.4A9 9 0 1 0 13 3zm-1 5v5l4.3 2.5.7-1.2-3.5-2.1V8z',
    mail: 'M3 5h18v14H3zm2 2v.4l7 4.7 7-4.7V7zm14 2.8-7 4.6-7-4.6V17h14z',
    door: 'M5 3h10v2H7v14h8v2H5zm11.6 4.6L21 12l-4.4 4.4-1.4-1.4 2-2H9v-2h8.2l-2-2z',
    key: 'M7 14a3 3 0 1 1 0-6 3 3 0 0 1 0 6zm5.6-4A6 6 0 1 0 12.6 14H15v3h3v-3h3v-4z',
    coin: 'M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zm-1 4h2v1.2c1.3.3 2.2 1.2 2.4 2.5h-1.9c-.2-.6-.7-1-1.5-1s-1.5.3-1.5.9.5.8 1.8 1.1c2 .4 3.2 1.1 3.2 2.7 0 1.3-1 2.3-2.5 2.6V18h-2v-1.1c-1.5-.3-2.6-1.3-2.7-2.7h1.9c.1.7.7 1.1 1.7 1.1s1.6-.4 1.6-1-.5-.9-1.9-1.2c-1.9-.4-3.1-1.1-3.1-2.6 0-1.3 1-2.2 2.5-2.5z',
    shield: 'M12 2 4 5v6c0 5 3.4 9.7 8 11 4.6-1.3 8-6 8-11V5zm0 2.2 6 2.2V11c0 4-2.6 7.7-6 8.9C8.6 18.7 6 15 6 11V6.4z',
    box: 'M3 7.2 12 3l9 4.2v9.6L12 21l-9-4.2zm9 2.1 6.4-2.7L12 4.2 5.6 6.6z',
    online: 'M12 4a8 8 0 0 0-8 8H2A10 10 0 0 1 12 2zm0 4a4 4 0 0 0-4 4H6a6 6 0 0 1 6-6zm0 2a2 2 0 1 1-2 2 2 2 0 0 1 2-2zm10 2a10 10 0 0 1-10 10v-2a8 8 0 0 0 8-8zm-4 0a6 6 0 0 1-6 6v-2a4 4 0 0 0 4-4z',
    refresh: 'M17.7 6.3A8 8 0 1 0 20 12h-2a6 6 0 1 1-1.8-4.3L13 11h7V4z',
    plus: 'M11 4h2v7h7v2h-7v7h-2v-7H4v-2h7z',
    sync: 'M12 4a8 8 0 0 1 7.4 5H17v2h6V5h-2v2.3A10 10 0 0 0 2 12h2a8 8 0 0 1 8-8zm8 8a8 8 0 0 1-15.4 3H7v-2H1v6h2v-2.3A10 10 0 0 0 22 12z',
    search: 'M10 3a7 7 0 0 1 5.6 11.2l5.1 5.1-1.4 1.4-5.1-5.1A7 7 0 1 1 10 3zm0 2a5 5 0 1 0 0 10 5 5 0 0 0 0-10z',
    chart: 'M4 20V10h3v10zm6 0V4h3v16zm6 0v-7h3v7z',
    bulb: 'M9 21h6v-1H9zm3-19a7 7 0 0 0-4 12.7V17a1 1 0 0 0 1 1h6a1 1 0 0 0 1-1v-2.3A7 7 0 0 0 12 2z',
    check: 'm9 16.2-3.5-3.5L4 14.2l5 5 11-11-1.5-1.4z',
    alert: 'M12 2 1 21h22zm0 4.5L19.5 19h-15zM11 10v4h2v-4zm0 6v2h2v-2z',
    pencil: 'M3 17.2V21h3.8L17.8 9.9 14 6.2zM20.7 7a1 1 0 0 0 0-1.4l-2.3-2.3a1 1 0 0 0-1.4 0l-1.8 1.8 3.8 3.8z',
    trash: 'M6 19a2 2 0 0 0 2 2h8a2 2 0 0 0 2-2V7H6zM19 4h-3.5l-1-1h-5l-1 1H5v2h14z',
    list: 'M3 5h2v2H3zm4 0h14v2H7zM3 11h2v2H3zm4 0h14v2H7zm-4 6h2v2H3zm4 0h14v2H7z',
    back: 'M20 11H7.8l5.6-5.6L12 4l-8 8 8 8 1.4-1.4L7.8 13H20z',
    pin: 'M16 9V4h1c.55 0 1-.45 1-1s-.45-1-1-1H7c-.55 0-1 .45-1 1s.45 1 1 1h1v5c0 1.66-1.34 3-3 3v2h5.97v7l1 1 1-1v-7H19v-2c-1.66 0-3-1.34-3-3z',
    up: 'M7.4 15.4 12 10.8l4.6 4.6L18 14l-6-6-6 6z', down: 'M7.4 8.6 12 13.2l4.6-4.6L18 10l-6 6-6-6z',
    top: 'M5 3h14v2H5zm7 4-6 6 1.4 1.4L11 10.8V21h2V10.8l3.6 3.6L18 13z',
    mic: 'M12 14a3 3 0 0 0 3-3V5a3 3 0 0 0-6 0v6a3 3 0 0 0 3 3zm6-3a6 6 0 0 1-12 0H4a8 8 0 0 0 7 7.9V21h2v-2.1a8 8 0 0 0 7-7.9z', // [RECRIADO] mic ban card
    mute: 'M16.5 12A4.5 4.5 0 0 0 14 8v2.2l2.5 2.5zM19 12a7 7 0 0 1-.6 2.8l1.5 1.5A9 9 0 0 0 21 12a9 9 0 0 0-7-8.8v2A7 7 0 0 1 19 12zM4.3 3 3 4.3 7.7 9H3v6h4l5 5v-6.7l4.3 4.3a7 7 0 0 1-2.3 1.2v2.1a9 9 0 0 0 3.7-1.8l2 2 1.3-1.3zM12 4 9.9 6.1 12 8.2z'
  };
  const icon = (name, cls = '') => `<svg class="${cls}" viewBox="0 0 24 24" aria-hidden="true"><path d="${UI[name] || UI.box}"/></svg>`;

  /** card: an icon chip (tone t-*), title, one line of explanation, header buttons, body */
  const card = ({ title = '', desc = '', ico = '', tone = 't-gray', acts = '', body = '', id = '', cls = '', flush = false }) =>
    `<section class="card ${cls}" ${id ? `id="${id}"` : ''}>${title ? `<header class="card-h">${ico ? `<span class="ico ${tone}">${icon(ico)}</span>` : ''}
      <div class="words"><h2>${esc(title)}</h2>${desc ? `<p>${esc(desc)}</p>` : ''}</div>${acts ? `<div class="acts">${acts}</div>` : ''}</header>` : ''}
      <div class="card-b ${flush ? 'flush' : ''}">${body}</div></section>`;
  const tip = html => `<div class="tip">${icon('bulb')}<div>${html}</div></div>`;
  const numBox = ({ label, value, sub = '', ico, tone, href = '' }) =>
    `<${href ? `a href="${href}"` : 'div'} class="num-box"><span class="ico ${tone}">${icon(ico)}</span><div><span>${esc(label)}</span><b>${value}</b>${sub ? `<small>${sub}</small>` : ''}</div></${href ? 'a' : 'div'}>`;
  /** big clickable task tiles: { href | data, ico, tone, title, desc } */
  const tiles = (list, cls = 'tiles') => `<div class="${cls}">${list.map(t => `<${t.href ? `a href="${t.href}"` : `button type="button" ${t.data || ''}`} class="tile ${t.on ? 'on' : ''}">
      <span class="ico ${t.tone}">${icon(t.ico)}</span><span><b>${esc(t.title)}</b>${t.desc ? `<small>${esc(t.desc)}</small>` : ''}</span></${t.href ? 'a' : 'button'}>`).join('')}</div>`;
  const empty = (text, ico = 'box') => `<div class="empty">${icon(ico)}<p>${esc(text)}</p></div>`;
  const loading = '<div class="loading">กำลังโหลด…</div>';
  const switchBox = (on, attrs = '') => `<label class="switch"><input type="checkbox" ${attrs} ${on ? 'checked' : ''}><span></span></label>`;
  const seg = (items, on, attr) => `<div class="seg">${items.map(([k, l]) => `<button type="button" data-${attr}="${k}" class="${k === on ? 'on' : ''}">${l}</button>`).join('')}</div>`;
  const tag = (text, tone = '') => `<span class="tag ${tone}">${text}</span>`;
  // Character.pef HP of a character, the same value as the player's shop card (without equipped bonuses): every item picker shows it
  const charaHp = r => r.cls === 6 && Number.isFinite(r.hp) && r.hp > 0 ? tag(`HP ${fmt(r.hp)}`, r.hp > 100 ? 'amber' : '') : '';
  const tbl = (head, rows) => `<div class="tbl"><table>${head ? `<thead><tr>${head}</tr></thead>` : ''}<tbody>${rows}</tbody></table></div>`;

  // ------------------------------------------------------------------ game pieces

  // The game's rank icon (ranks 0-54), else the drawn badge of ranks.js.
  const rankIcon = (id, size = '') => `<span class="rank-ico ${size}" title="${esc(R.name(id))} · ยศ ${esc(id)}">${A.rank(id, size === 'lg' ? 56 : size === 'md' ? 32 : 26) || R.svg(id)}</span>`;

  const CAT_ICONS = {
    gun: 'M2 9h13l2-2h5v4h-3l-1 2h-4l-1.5 5H9l1.2-5H6.5L5 15H2z', pistol: 'M3 6h16v5h-5l-1 2h-3l-2 6H4l2-8H3z',
    knife: 'M3 20.5 11.5 12l1.6 1.6L4.6 22zM12.5 11 20 3h1.5v2.6L14 13z', bomb: 'M11 8.1a7 7 0 1 0 2 0V6h-2zM14.5 5 17 2.5l1.3 1.3-2.5 2.5z',
    person: UI.user, head: 'M4 14a8 8 0 0 1 16 0v1.5H4zM3 17h18v2.5H3z', mask: 'M3 7.5c3.5-2.2 14.5-2.2 18 0 0 6.5-3 11-9 11s-9-4.5-9-11zm4 3h4v2H7zm6 0h4v2h-4z',
    box: UI.box, coin: UI.coin
  };
  const CATS = {
    1: ['ปืนหลัก', 'gun'], 2: ['ปืนรอง', 'pistol'], 3: ['มีด', 'knife'], 4: ['ระเบิดมือ', 'bomb'], 5: ['ระเบิดพิเศษ', 'bomb'],
    6: ['ตัวละคร', 'person'], 7: ['หมวก / ผม', 'head'], 8: ['หน้ากาก', 'mask'], 15: ['ไดโน', 'person'], 16: ['ไอเทมเอฟเฟกต์', 'box'],
    17: ['คูปองบูสต์', 'coin'], 18: ['ไอเทมใช้งาน', 'box'], 27: ['หมวกเบเร่ต์', 'head'],
    30: ['จี้ห้อยอาวุธ', 'box'], 34: ['นามบัตร', 'box'], 35: ['นามบัตรพิเศษ', 'box'], 37: ['คูปอง EXP ซีซัน', 'coin']
  };
  const catName = cls => (CATS[cls] || [`หมวด ${cls}`])[0];
  const itemName = item => item.name || `ไอเทม #${item.id}`;
  // The game's picture of an item (icons index of the pbx export), else the category icon.
  function itemPic(id, cls, size = '') {
    const box = state.customBoxes?.find(b => b.id === Number(id));
    if (box) return `<span class="pic ${size}"><img src="${esc(new URL(box.image.replace(/^\//, ''), apiBase).href)}" alt="" style="width:100%;height:100%;object-fit:contain"></span>`;
    const art = A.item(id);
    if (art) return `<span class="pic ${size}">${art}</span>`;
    const c = cls != null ? cls : Math.floor(Number(id) / 100000);
    return `<span class="pic none ${size}"><svg viewBox="0 0 24 24"><path d="${CAT_ICONS[(CATS[c] || [0, 'box'])[1]]}"/></svg></span>`;
  }
  /** item classes the browser client shows (the server knows; the category list as a fallback) */
  async function itemClasses() {
    if (!state.classes) {
      try { state.classes = await api('/api/catalog/classes'); } catch (e) { state.classes = Object.keys(CATS).map(Number); }
    }
    return state.classes;
  }

  const loginText = value => (value ? dt(value) : 'ยังไม่เคยเข้าเกม');
  function whereText(online) {
    if (!online) return 'ออฟไลน์';
    switch (online.where) {
      case 'server': return `เซิร์ฟเวอร์ ${online.serverId} · กำลังเลือกช่อง`;
      case 'lobby': return `อยู่ล็อบบี้ · เซิร์ฟ ${online.serverId}`;
      case 'room': return `อยู่ในห้อง #${online.roomId + 1} ${online.roomName || ''}`;
      case 'battle': return `กำลังเล่น · ห้อง #${online.roomId + 1} ${online.roomName || ''}`;
      default: return 'ออนไลน์';
    }
  }
  function accessTag(level) {
    if (level >= 100) return tag('GM', 'orange');
    if (level >= 50) return tag('MOD', 'blue');
    if (level === 2) return tag('VIP', 'violet');
    if (level < 0) return tag('แบนถาวร', 'red');
    return '';
  }
  function statusTags(p) {
    const online = p.online ? tag(p.online.where === 'battle' ? 'กำลังเล่น' : 'ออนไลน์', 'green') : '';
    const ban = p.bannedUntil && p.access >= 0 ? tag(`แบนถึง ${esc(dt(p.bannedUntil))}`, 'red') : '';
    const auto = p.autoBan ? tag('แบนอัตโนมัติ', 'red') : '';
    const mute = p.mutedUntil ? tag('ปิดแชตอยู่', 'amber') : '';
    return `<span class="tags">${online}${accessTag(p.access)}${ban}${auto}${mute}</span>`;
  }
  const playerName = p => p.nickname || p.username || `ID ${p.id}`;
  const who = (p, sub) => `<div class="who">${rankIcon(p.rank, 'md')}<div><b>${esc(p.nickname || '(ยังไม่ตั้งชื่อ)')}</b><small>${sub}</small></div></div>`;

  const PERMANENT_CLASSES = new Set([1, 2, 3, 4, 6, 7, 8, 27]);
  function suggestGrant(item) {
    if (PERMANENT_CLASSES.has(item.cls)) return { mode: 'permanent', amount: 1 };
    const first = (item.counts || [])[0] || 1;
    if (first >= 3600) return { mode: 'days', amount: Math.max(1, Math.round(first / 86400)) };
    return { mode: 'units', amount: first };
  }
  function itemState(item) {
    if (item.equip === 3) return tag('ถาวร', 'green');
    if (item.equip === 2) return item.expired ? tag(`หมดอายุ ${esc(dt(item.expires))}`, 'red') : tag(`ใช้อยู่ · หมด ${esc(dt(item.expires) || '?')}`, 'blue');
    if (item.count < 3600) return tag(`${fmt(item.count)} ชิ้น`);
    return tag(`ยังไม่เปิดใช้ · ${fmt(Math.round(item.count / 8640) / 10)} วัน`);
  }

  // How the PC client sells a copy of a weapon (server webclient.ts classifyVariants): the standard item is the one the shop sells;
  // the others are the same weapon handed out another way. Shared by itemBrowser (give.js) and itemSearch({ variants: true }).
  const VARIANTS = [['standard', 'รุ่นมาตรฐาน'], ['durability', 'ความทนทาน'], ['title', 'ซื้อด้วยฉายา'], ['event', 'ไอเทมอีเวนต์'],
    ['point', 'ซื้อด้วย Point'], ['period', 'เช่ารายวัน'], ['other', 'อื่นๆ']];

  // Catalogue search (items the browser client shows) -> pick an item. `onPick(item)` decides what happens next.
  // `variants: true` shows one group of sale copies at a time (the standard items first, a tab per other group) instead of every copy
  // of a weapon in one list; pages that pick a shop good (the copy is the point) leave it off.
  function itemSearch(root, onPick, { accept = () => true, initialQuery = '', initialClass = '0', emptyText = 'ไม่พบไอเทม (มีเฉพาะไอเทมที่เกมเวอร์ชันเว็บแสดงได้)', variants = false } = {}) {
    root.innerHTML = `<div class="row nw"><label class="search grow">${icon('search')}<input type="search" data-q placeholder="พิมพ์ชื่อไอเทม หรือรหัส เช่น AK, Kriss"></label>
      <select data-c><option value="0">ทุกหมวด</option></select></div>${variants ? '<div class="ib-vars seg hidden" data-vars style="margin-top:8px"></div>' : ''}<div class="results" data-r></div>`;
    const q = $('[data-q]', root), c = $('[data-c]', root), results = $('[data-r]', root), bar = $('[data-vars]', root);
    q.value = initialQuery;
    let items = [], all = [], variant = 'standard';
    const show = () => {
      if (variants) {
        const count = {};
        for (const i of all) count[i.variant || 'standard'] = (count[i.variant || 'standard'] || 0) + 1;
        if (!count[variant]) variant = count.standard ? 'standard' : (VARIANTS.find(([k]) => count[k]) || VARIANTS[0])[0];
        const groups = VARIANTS.filter(([k]) => count[k]);
        bar.classList.toggle('hidden', groups.length < 2);
        bar.innerHTML = groups.map(([k, label]) => `<button type="button" data-v="${k}" class="${k === variant ? 'on' : ''}">${esc(label)} <small>${fmt(count[k])}</small></button>`).join('');
        items = all.filter(i => (i.variant || 'standard') === variant);
      } else items = all;
      results.innerHTML = items.length ? items.map((item, i) =>
        `<button type="button" data-i="${i}">${itemPic(item.id, item.cls)}<span class="name">${esc(itemName(item))}</span>${charaHp(item)}<span class="small muted">${esc(catName(item.cls))}</span><span class="mono small muted">${item.id}</span></button>`).join('')
        : `<div class="hint">${esc(emptyText)}</div>`;
    };
    const search = debounce(async () => {
      const query = q.value.trim();
      if (!query && c.value === '0') { all = []; items = []; results.innerHTML = ''; if (bar) bar.classList.add('hidden'); return; }
      results.innerHTML = '<div class="hint">กำลังค้นหา…</div>';
      try {
        // the tabs count what came back, so ask for more than the plain list's 80
        all = (await api(`/api/catalog?q=${encodeURIComponent(query)}&cls=${c.value}${variants ? '&limit=400' : ''}`)).filter(accept);
        variant = 'standard'; // a new search opens on its standard items
        show();
      } catch (e) { results.innerHTML = `<div class="err-box">${esc(e.message)}</div>`; }
    }, 250);
    q.oninput = search;
    c.onchange = search;
    if (bar) bar.onclick = e => { const b = e.target.closest('[data-v]'); if (b) { variant = b.dataset.v; show(); } };
    itemClasses().then(list => {
      c.insertAdjacentHTML('beforeend', list.filter(cls => accept({ id: cls * 100000, cls })).map(cls => `<option value="${cls}">${esc(catName(cls))}</option>`).join(''));
      c.value = [...c.options].some(o => o.value === String(initialClass)) ? String(initialClass) : '0';
      if (q.value.trim() || c.value !== '0') search();
    });
    results.onclick = e => { const b = e.target.closest('[data-i]'); if (b) onPick(items[Number(b.dataset.i)]); };
    return { focus: () => q.focus() };
  }

  // Item search + "ถาวร / กำหนดวัน / จำนวนชิ้น". `onSubmit(item, mode, amount, button)`.
  function itemGrant(root, onSubmit, submitLabel = 'ให้ไอเทม') {
    root.innerHTML = '<div data-search></div><div data-sel class="stack s hidden"></div>';
    const searchBox = $('[data-search]', root), sel = $('[data-sel]', root);
    const finder = itemSearch(searchBox, pick);
    function pick(item) {
      const suggestion = suggestGrant(item);
      let mode = suggestion.mode;
      searchBox.classList.add('hidden');
      sel.classList.remove('hidden');
      sel.innerHTML = `<div class="picked">${itemPic(item.id, item.cls)}<div class="grow"><b>${esc(itemName(item))}</b>
          <div class="small muted">รหัส ${item.id} · ${esc(catName(item.cls))}</div>${charaHp(item)}</div>
          <button type="button" class="btn sm" data-clear>เปลี่ยนไอเทม</button></div>
        <div class="field"><span>ให้แบบไหน</span>${seg([['permanent', 'ถาวร'], ['days', 'กำหนดวัน'], ['units', 'จำนวนชิ้น']], mode, 'm')}</div>
        <div class="field" data-amount-row><span data-unit-label>จำนวน</span><div class="row"><input type="number" data-amount min="1" value="${suggestion.amount}" class="n w-s">
          <span class="chips-pick" data-presets></span></div></div>
        <div><button type="button" class="btn go lg" data-go>${icon('gift')}${esc(submitLabel)}</button></div>`;
      const amount = $('[data-amount]', sel), unit = $('[data-unit-label]', sel), presets = $('[data-presets]', sel), row = $('[data-amount-row]', sel);
      const setMode = next => {
        mode = next;
        $$('[data-m]', sel).forEach(b => b.classList.toggle('on', b.dataset.m === mode));
        row.classList.toggle('hidden', mode === 'permanent');
        unit.textContent = mode === 'days' ? 'กี่วัน' : 'กี่ชิ้น';
        presets.innerHTML = (mode === 'days' ? [1, 3, 7, 30, 90] : [1, 5, 10, 50, 100]).map(v => `<button type="button" class="btn sm" data-p="${v}">${v}</button>`).join('');
      };
      setMode(mode);
      sel.onclick = async e => {
        if (e.target.closest('[data-clear]')) { sel.classList.add('hidden'); searchBox.classList.remove('hidden'); finder.focus(); return; }
        const m = e.target.closest('[data-m]'); if (m) { setMode(m.dataset.m); return; }
        const p = e.target.closest('[data-p]'); if (p) { amount.value = p.dataset.p; return; }
        const go = e.target.closest('[data-go]');
        if (go) await onSubmit(item, mode, Math.max(1, parseInt(amount.value, 10) || 1), go);
      };
    }
  }

  // Search box that adds players as chips (or keeps exactly one with multiple: false).
  function playerPicker(root, { multiple = true, initial = [], onChange = () => {}, placeholder } = {}) {
    const picked = new Map(initial.map(p => [String(p.id), p]));
    root.innerHTML = `<div><div class="chips" data-chips></div>
      <div class="pp-search"><label class="search">${icon('search')}<input type="search" data-pq autocomplete="off" placeholder="${esc(placeholder || 'พิมพ์ชื่อในเกม ชื่อบัญชี หรือ ID')}"></label>
      <div class="drop hidden" data-drop></div></div></div>`;
    const chips = $('[data-chips]', root), input = $('[data-pq]', root), drop = $('[data-drop]', root);
    let results = [];
    const draw = (notify = true) => {
      chips.innerHTML = picked.size ? [...picked.values()].map(p => `<span class="chip">${rankIcon(p.rank)}<b>${esc(playerName(p))}</b><small class="muted">#${p.id}</small>
        <button type="button" data-unpick="${p.id}" aria-label="เอาออก" title="เอาออก">×</button></span>`).join('')
        : `<span class="hint">${multiple ? 'ยังไม่ได้เลือก — ค้นหาแล้วกดชื่อ เลือกได้หลายคน' : 'ยังไม่ได้เลือกผู้เล่น'}</span>`;
      if (notify) onChange([...picked.values()]);
    };
    const add = p => {
      if (!p) return;
      if (!multiple) picked.clear();
      picked.set(String(p.id), p);
      input.value = '';
      drop.classList.add('hidden');
      draw();
      if (multiple) input.focus();
    };
    const search = debounce(async () => {
      const q = input.value.trim();
      if (!q) { drop.classList.add('hidden'); return; }
      try {
        const data = await api(`/api/players?q=${encodeURIComponent(q)}&filter=all&page=0`);
        results = data.rows.slice(0, 8);
        drop.innerHTML = results.length ? results.map((p, i) => `<button type="button" data-pick="${i}" class="${picked.has(String(p.id)) ? 'on' : ''}">${rankIcon(p.rank)}
          <span class="grow"><b>${esc(p.nickname || '(ยังไม่ตั้งชื่อ)')}</b><small>${esc(p.username)} · ID ${p.id}</small></span>
          ${p.online ? tag('ออนไลน์', 'green') : ''}</button>`).join('')
          : '<div class="hint">ไม่พบผู้เล่น</div>';
      } catch (e) { drop.innerHTML = `<div class="err-box">${esc(e.message)}</div>`; }
      drop.classList.remove('hidden');
    }, 200);
    input.oninput = search;
    input.onfocus = () => { if (input.value.trim()) search(); };
    input.onblur = () => setTimeout(() => drop.classList.add('hidden'), 150);
    input.onkeydown = e => {
      if (e.key === 'Enter') { e.preventDefault(); add(results[0]); }
      if (e.key === 'Escape') drop.classList.add('hidden');
    };
    drop.onmousedown = e => e.preventDefault();
    root.onclick = e => {
      const pick = e.target.closest('[data-pick]');
      if (pick) { add(results[Number(pick.dataset.pick)]); return; }
      const un = e.target.closest('[data-unpick]');
      if (un) { picked.delete(String(un.dataset.unpick)); draw(); }
    };
    draw(false);
    return { get: () => [...picked.values()], add, clear: () => { picked.clear(); draw(); } };
  }

  // ------------------------------------------------------------------ GM history

  const ACTIONS = {
    'mail-settings': 'ตั้งค่าอีเมลเซิร์ฟเวอร์', 'mail-test': 'ส่งเมลทดสอบ',
    login: 'เข้าสู่ระบบ', season: 'Season Pass', rank: 'เปลี่ยนยศ', currency: 'เงิน', exp: 'EXP', access: 'สิทธิ์', nickname: 'เปลี่ยนชื่อ',
    'browser-ban': 'แบนเบราว์เซอร์', 'browser-unban': 'ปลดแบนเบราว์เซอร์', 'mic-ban': 'แบนไมค์', 'mic-unban': 'ปลดแบนไมค์',
    ban: 'แบน', unban: 'ปลดแบน', mute: 'ปิดแชต', kick: 'เตะออก', 'kick-all': 'เตะทุกคน', message: 'จดหมาย', 'item-add': 'ให้ไอเทม', 'item-edit': 'แก้ไอเทม',
    'clan-picture-reset': 'ลบรูปแคลน', // [RECRIADO] (owner 2026-11-22) pages-clan-pictures.js
    'clan-namecard-remove': 'ลบนามบัตรแคลน',
    'item-remove': 'ลบไอเทม', announce: 'ประกาศ', 'auto-announce': 'ประกาศอัตโนมัติ', 'auto-announcement-settings': 'ตั้งประกาศอัตโนมัติ', 'end-match': 'จบแมตช์', password: 'รีเซ็ตรหัสผ่าน', 'account-email': 'ตั้งอีเมลกู้รหัสผ่าน', 'discord-unlink': 'ยกเลิกการผูก Discord', shop: 'ร้านค้า', event: 'อีเวนต์',
    server: 'เซิร์ฟเวอร์', 'shop-favorite': 'ติดดาวสินค้า', 'shop-front': 'ลำดับหน้าร้าน', 'shop-sale-end': 'หมดเวลาขาย', apply: 'ส่งเข้าเกม', reload: 'รีโหลดข้อมูล', settings: 'ตั้งค่า', 'match-transport': 'การเชื่อมต่อแมตช์', 'asset-source': 'แหล่งโหลด Assets', 'bug-remove': 'ลบรายงานบั๊ก', starter: 'ของผู้เล่นใหม่',
    'code-add': 'สร้างโค้ด', 'code-remove': 'ลบโค้ด', gacha: 'กาชา', 'gm-user': 'ผู้ใช้ GM', 'account-delete': 'ลบบัญชี',
    anticheat: 'ระบบกันโกง', 'anticheat-remove': 'ลบรายงานโกง', maintenance: 'เปิด / ปิดปรับปรุง',
    'top-donate-welcome': 'ตั้งประกาศท็อปโดเนท', 'top-donate-welcome-test': 'ส่งตัวอย่างประกาศท็อปโดเนท'
  };
  /** GM history as a table; `player: false` drops the player column (one player's own history). */
  function logTable(rows, { player = true } = {}) {
    if (!rows.length) return empty('ยังไม่มีประวัติ', 'history');
    return tbl(`<th>เวลา</th><th>GM</th><th>ทำอะไร</th>${player ? '<th>ผู้เล่น</th>' : ''}<th>รายละเอียด</th>`,
      rows.map(l => `<tr><td class="small muted tn nw">${esc(dt(l.at))}</td><td class="nw"><b>${esc(l.actor)}</b></td><td class="nw">${tag(esc(ACTIONS[l.action] || l.action))}</td>
        ${player ? `<td class="nw">${l.playerId ? `<a class="link" href="#/player/${l.playerId}">${esc(l.nickname || 'ID ' + l.playerId)}</a>` : '<span class="muted">—</span>'}</td>` : ''}
        <td class="small detail">${esc(l.detail)}</td></tr>`).join(''));
  }
  const REPORT_TYPES = { 0: 'อื่น ๆ', 2: 'ใช้โปรแกรมโกง', 4: 'ด่าทอผู้อื่น', 6: 'โกง + ด่าทอ' };
  const uptime = seconds => {
    const d = Math.floor(seconds / 86400), h = Math.floor(seconds % 86400 / 3600), m = Math.floor(seconds % 3600 / 60);
    return (d ? `${d} วัน ` : '') + (h ? `${h} ชม. ` : '') + `${m} นาที`;
  };

  // ------------------------------------------------------------------ shell: login, top bar, pending changes

  function showLogin() {
    state.cleanups.splice(0).forEach(dispose => dispose());
    clearInterval(state.statusTimer);
    state.timers.forEach(clearInterval);
    state.timers = [];
    state.me = null;
    $('#app').classList.add('hidden');
    $('#login').classList.remove('hidden');
    setTimeout(() => $('#loginPassword').focus(), 0);
  }

  /** me = { name, owner, perms } from /api/login or /api/session (game-server/src/gm/users.ts PERMS) */
  async function onLogin(me) {
    state.me = { name: me.name, owner: !!me.owner, perms: me.perms || [], features: Array.isArray(me.features) ? me.features : [] };
    $('#meName').textContent = me.name;
    $('#meAvatar').textContent = (me.name || 'G').slice(0, 1).toUpperCase();
    $('#meRole').textContent = me.owner ? 'เจ้าของ · ทุกสิทธิ์' : `ผู้ใช้ GM · ${state.me.perms.length} สิทธิ์`;
    drawNav();
    $('.finder').classList.toggle('hidden', !can('players'));
    $('#login').classList.add('hidden');
    $('#app').classList.remove('hidden');
    try { state.rankInfo = await api('/api/ranks'); } catch (e) { toast(e.message, true); }
    await A.ready; // item / rank pictures and the Thai names (cached by the browser after the first load)
    if (state.me.features.includes('custom-boxes')) {
      try { state.customBoxes = (await api('/api/game/custom-boxes')).boxes; } catch { state.customBoxes = []; }
    }
    refreshStatus();
    clearInterval(state.statusTimer);
    state.statusTimer = setInterval(() => { if (!document.hidden) refreshStatus(); }, 5000);
    route();
  }

  /** uptime for the status bar: 3d 04:12 */
  const upShort = seconds => {
    const d = Math.floor(seconds / 86400), h = Math.floor(seconds % 86400 / 3600), m = Math.floor(seconds % 3600 / 60);
    return `${d ? d + 'd ' : ''}${pad2(h)}:${pad2(m)}`;
  };

  async function refreshStatus() {
    try {
      const s = await api('/api/status');
      state.status = s;
      state.onlineCount = s.online;
      $('#liveServer').innerHTML = '<span class="led on"></span>RUNNING';
      $('#liveOnline').textContent = fmt(s.online);
      $('#liveRooms').textContent = `${fmt(s.rooms)} / ${fmt(s.playing)}`;
      $('#liveRooms').title = `ห้อง ${fmt(s.rooms)} · กำลังแข่ง ${fmt(s.playing)}`;
      $('#liveUptime').textContent = upShort(s.uptimeSeconds || 0);
      renderPending(s.pending || []);
      // the owner changed this GM's rights: menu and page follow without a new login
      if (s.me && state.me && JSON.stringify(s.me.perms) !== JSON.stringify(state.me.perms)) {
        await onLogin(s.me);
        toast('สิทธิ์ของคุณถูกเปลี่ยนโดยเจ้าของ');
      }
      return s;
    } catch (e) {
      $('#liveServer').innerHTML = '<span class="led off"></span>OFFLINE';
      return null;
    }
  }

  // Shop, event and server edits sit in the database until "ส่งเข้าเกม".
  const SCOPES = { shop: 'ร้านค้า', events: 'อีเวนต์', channels: 'เซิร์ฟเวอร์' };
  const SCOPE_PAGES = { shop: 'shop/items', events: 'shop/events', channels: 'system/servers' };
  function renderPending(scopes) {
    const bar = $('#pending');
    const list = scopes.filter(s => SCOPES[s] && can(s === 'channels' ? 'system' : 'shop')); // what this GM may send (server.ts /api/apply)
    bar.classList.toggle('hidden', !list.length);
    if (list.length) $('span', bar).textContent = `แก้ ${list.map(s => SCOPES[s]).join(' · ')} แล้วแต่ยังไม่ส่งเข้าเกม — ผู้เล่นยังเห็นแบบเดิมจนกว่าจะกดปุ่มนี้`;
    const waiting = new Set(list.map(s => SCOPE_PAGES[s]));
    $$('#sidenav a').forEach(a => {
      const n = $('.n', a);
      if (waiting.has(a.dataset.nav) && !n) a.insertAdjacentHTML('beforeend', '<span class="n">รอส่ง</span>');
      else if (!waiting.has(a.dataset.nav) && n) n.remove();
    });
  }
  async function applyPending(button, scopes = []) {
    const result = await act(button, () => api('/api/apply', { method: 'POST', body: { scopes } }));
    if (result) await refreshStatus();
    return result;
  }
  $('#pendingApply').onclick = e => applyPending(e.target);
  // any [data-apply="scope,scope"] button on a page (empty = everything pending); one listener for every page
  view.addEventListener('click', e => {
    const b = e.target.closest('[data-apply]');
    if (b) applyPending(b, b.dataset.apply.split(',').filter(Boolean));
  });

  $('#loginForm').onsubmit = async e => {
    e.preventDefault();
    const button = $('button[type=submit]', e.target);
    $('#loginError').textContent = '';
    if ($('#loginName').value.trim() && $('#loginName').value.trim() === $('#loginPassword').value) {
      // the start script copies the password: pasted into the name box it would show in the top bar and the work log
      $('#loginError').textContent = 'ช่องชื่อเป็นรหัสผ่าน — ใส่ชื่อของคุณในช่องชื่อ แล้ววางรหัสผ่านในช่องรหัสผ่าน';
      $('#loginName').value = '';
      $('#loginName').focus();
      return;
    }
    button.disabled = true;
    try {
      const result = await api('/api/login', { method: 'POST', body: { password: $('#loginPassword').value, name: $('#loginName').value.trim() } });
      try { localStorage.setItem('gm-name', result.name); } catch (err) { /* ignore */ }
      $('#loginPassword').value = '';
      await onLogin(result);
    } catch (err) {
      $('#loginError').textContent = err.message;
    } finally { button.disabled = false; }
  };
  $('#meBtn').onclick = e => { e.stopPropagation(); $('#meMenu').classList.toggle('hidden'); };
  document.addEventListener('click', e => { if (!e.target.closest('#meMenu')) $('#meMenu').classList.add('hidden'); });
  $('#logoutBtn').onclick = async () => { try { await api('/api/logout', { method: 'POST', body: {} }); } catch (e) { /* ignore */ } showLogin(); };
  $('#themeBtn').onclick = () => {
    $('#meMenu').classList.add('hidden');
    const next = document.documentElement.dataset.theme === 'dark' ? 'light' : 'dark';
    document.documentElement.dataset.theme = next;
    try { localStorage.setItem('gm-theme-v3', next); } catch (e) { /* ignore */ }
  };
  // phone width: the side menu slides in over the page
  $('#menuToggle').onclick = () => $('#app').classList.toggle('nav-open');
  $('#sideBack').onclick = () => $('#app').classList.remove('nav-open');
  try { $('#loginName').value = localStorage.getItem('gm-name') || ''; } catch (e) { /* ignore */ }

  // Top bar finder: a player from any page. Enter opens the first match (or the player list with the text).
  (() => {
    const input = $('#finder'), drop = $('#finderDrop');
    let found = [], foundFor = '';
    const close = () => drop.classList.add('hidden');
    const search = debounce(async () => {
      const q = input.value.trim();
      if (!q) { close(); return; }
      try {
        found = (await api(`/api/players?q=${encodeURIComponent(q)}&filter=all&page=0`)).rows.slice(0, 8);
        foundFor = q;
        drop.innerHTML = found.length ? found.map((p, i) => `<button type="button" data-top="${i}">${rankIcon(p.rank)}
          <span class="grow"><b>${esc(p.nickname || '(ยังไม่ตั้งชื่อ)')}</b><small>${esc(p.username)} · ID ${p.id}</small></span>
          ${p.online ? tag('ออนไลน์', 'green') : ''}</button>`).join('') : '<div class="hint">ไม่พบผู้เล่น</div>';
      } catch (e) { drop.innerHTML = `<div class="err-box">${esc(e.message)}</div>`; }
      drop.classList.remove('hidden');
    }, 200);
    const done = () => { input.value = ''; close(); input.blur(); };
    input.oninput = search;
    input.onfocus = () => { if (input.value.trim()) search(); };
    input.onblur = () => setTimeout(close, 150);
    input.onkeydown = e => {
      if (e.key === 'Escape') { close(); return; }
      if (e.key !== 'Enter') return;
      e.preventDefault();
      const q = input.value.trim();
      if (!q) return;
      if (found.length && foundFor === q) { const p = found[0]; done(); location.hash = `#/player/${p.id}`; return; }
      state.playerQuery = { q, filter: 'all', page: 0 };
      done();
      if (location.hash.startsWith('#/players/list')) route(); else location.hash = '#/players/list';
    };
    drop.onmousedown = e => e.preventDefault();
    drop.onclick = e => { const b = e.target.closest('[data-top]'); if (b) { const p = found[Number(b.dataset.top)]; done(); location.hash = `#/player/${p.id}`; } };
  })();

  // ------------------------------------------------------------------ sections, pages, router

  // perm: the right a page needs (game-server/src/gm/users.ts PERMS; a list = any of them, 'owner' = the gm-panel.ini account)
  const SECTIONS = [
    { key: 'home', label: 'ภาพรวม', code: 'OVERVIEW', icon: 'chart', tone: 't-orange', pages: [
      { key: 'overview', label: 'แดชบอร์ด', icon: 'chart', desc: 'สถานะเซิร์ฟเวอร์ตอนนี้ และทางลัดไปทุกงานของ GM' },
      { key: 'console', perm: 'system', label: 'Live Console', icon: 'code', desc: 'บันทึกเซิร์ฟเวอร์สดและคำสั่งจัดการ PB' },
      { key: 'performance', perm: 'system', label: 'Performance', icon: 'chart', desc: 'CPU หน่วยความจำ และเวลาตอบสนองของโปรเซสเกม อัปเดตทุก 5 วินาที' }] },
    { key: 'players', label: 'ผู้เล่น', code: 'PLAYERS', icon: 'players', tone: 't-blue', pages: [
      { key: 'list', perm: 'players', label: 'รายชื่อผู้เล่น', icon: 'players', desc: 'ค้นหาผู้เล่น แล้วกดที่ชื่อเพื่อให้ของ ให้เงิน เปลี่ยนยศ หรือลงโทษ' },
      { key: 'top', perm: 'players', label: 'อันดับผู้เล่น', icon: 'trophy', desc: '50 อันดับแรกของเซิร์ฟเวอร์ (ไม่รวมบัญชีที่ถูกแบนถาวร)' }] },
    { key: 'give', label: 'แจกของ', code: 'REWARDS', icon: 'gift', tone: 't-green', pages: [
      { key: 'send', perm: ['give', 'message'], label: 'ส่งของให้ผู้เล่น', icon: 'gift', desc: 'ส่งไอเทม เงิน หรือจดหมาย ให้คนเดียว หลายคน หรือทุกคนในครั้งเดียว',
        tip: '<b>เลือกผู้รับ</b> แล้วกดที่ของเพื่อใส่ <b>ตะกร้า</b> ใส่ได้หลายชิ้น จากนั้นกด <b>ส่งทั้งหมด</b> ครั้งเดียว — คนที่ออฟไลน์จะได้รับตอนเข้าเกมครั้งถัดไป' },
      { key: 'starter', perm: 'starter', label: 'ของผู้เล่นใหม่', icon: 'userPlus', desc: 'ตั้งว่าบัญชีที่สมัครใหม่จะได้เงินและไอเทมอะไรบ้าง' }] },
    { key: 'care', label: 'ดูแลเกม', code: 'MODERATION', icon: 'shield', tone: 't-red', pages: [
      { key: 'rooms', perm: 'rooms', label: 'ห้องที่เปิดอยู่', icon: 'battle', desc: 'ดูห้องและแมตช์ที่กำลังเล่น อัปเดตทุก 4 วินาที — จบแมตช์หรือเตะผู้เล่นได้' },
      { key: 'announce', perm: ['message', 'punish'], label: 'ประกาศ', icon: 'megaphone', desc: 'ส่งประกาศทันที ตั้งประกาศอัตโนมัติ หรือเตะทุกคนออกก่อนปิดเซิร์ฟเวอร์' },
      { key: 'bans', perm: 'punish', label: 'แบน / ปิดแชต', icon: 'ban', desc: 'ดูคนที่ถูกแบนอยู่ ปลดแบน หรือแบนผู้เล่นใหม่' },
      { key: 'anticheat', perm: 'reports', label: 'ตรวจจับโกง', icon: 'alert', desc: 'เซิร์ฟเวอร์คุมการต่อสู้และผลแมตช์ · รายงานเป็นข้อมูลประกอบให้ทีมงานตรวจสอบ' },
      { key: 'reports', perm: 'reports', label: 'ผู้เล่นรายงาน', icon: 'flag', desc: 'ผู้เล่นกดรายงานกันในเกม (โกง / ด่าทอ) — ตรวจแล้วกด “ลงโทษ”' },
      { key: 'bugs', perm: 'reports', label: 'รายงานบั๊ก', icon: 'bug', desc: 'ผู้เล่นแจ้งปัญหาจากในเกม พร้อมข้อมูลแมพ ปิง และข้อผิดพลาดในเบราว์เซอร์' },
      { key: 'perf', perm: 'reports', label: 'เฟรมเรตผู้เล่น', icon: 'chart', desc: 'รายงานอัตโนมัติจากเครื่องผู้เล่นทุก 60 วินาทีของแมตช์: FPS การ์ดจอ ขนาดภาพ และสาเหตุที่กระตุก' },
      // [RECRIADO] (owner 2026-11-22) pages-clan-pictures.js
      { key: 'clan-pictures', perm: 'punish', feature: 'clan-pictures', label: 'รูปแคลนที่อัปโหลด', icon: 'flag', desc: 'รูป PNG ที่หัวแคลนอัปโหลดเป็นตราแคลน (ใช้บัตรเปลี่ยนตราแคลน) — แคปหลักฐาน + ลบรูปที่ไม่เหมาะสม แคลนจะกลับไปใช้ตราเดิมของเกม' },
      { key: 'clan-namecards', perm: 'punish', feature: 'clan-namecards', label: 'นามบัตรแคลน', icon: 'ticket', desc: 'นามบัตรที่หัวแคลนอัปโหลด (แคลนละ 1 แบบ สมาชิกได้ในกระเป๋าอัตโนมัติ) — แคปหลักฐาน + ลบรูปที่ไม่เหมาะสม และส่งจดหมายเตือนหัวแคลน' }] },
    { key: 'shop', label: 'ร้านค้า & อีเวนต์', code: 'ECONOMY', icon: 'shop', tone: 't-violet', pages: [
      { key: 'topup', perm: 'topup', feature: 'truemoney-topup', label: 'เติมเงิน', icon: 'gift', desc: 'เปิด/ปิดแต่ละช่องทาง ตั้งเรท Cash / Diamond ดูประวัติ และตรวจรายการเติมเงินค้าง' },
      { key: 'premium', perm: 'shop', feature: 'premium-shop', label: 'ร้านพรีเมียม', icon: 'gift', desc: 'เปิด/ปิดร้านเพชร ตั้งราคาเพชรรายชิ้น เลือกสกินและไอเทมที่ขาย และดูการขายล่าสุด' },
      { key: 'favorites', perm: 'shop', label: 'รายการติดดาว', icon: 'star', desc: 'สินค้าที่ติดดาวไว้ — ค้นหา แยกทุกหมวด และจัดการร้านได้ตามเดิม',
        tip: 'กดดาวเพื่อเก็บหรือเอาออกจากรายการ · ดาวบันทึกทันทีและคงอยู่หลังปิดหน้า' },
      { key: 'front', perm: 'shop', feature: 'shop-front', label: 'ลำดับหน้าร้าน', icon: 'pin', desc: 'เลือกว่าสินค้าชิ้นไหนอยู่หน้าสุดของร้านและเรียงลำดับเอง — บันทึกแล้วผู้เล่นเห็นเมื่อเปิดร้านครั้งถัดไป',
        tip: 'ค้นหาสินค้าทางขวาแล้วกด <b>ปักหน้าสุด</b> · จัดลำดับด้วยปุ่มลูกศร หรือพิมพ์เลขตำแหน่ง · เสร็จแล้วกด <b>บันทึกและใช้ทันที</b> (ไม่ต้องกด “ส่งเข้าเกม”) · สินค้าที่ซ่อนขายอยู่จะยังไม่ขึ้นร้านแม้ปักไว้' },
      { key: 'items', perm: 'shop', label: 'ไอเทมในร้าน', icon: 'shop', desc: 'เปิด/ซ่อนการขาย ตั้งราคา ป้าย และส่วนลด — มีเฉพาะไอเทมที่เกมเวอร์ชันเว็บแสดงได้',
        tip: 'สวิตช์เลื่อนไปทางขวา = <b>เปิดขาย</b> · แก้เสร็จแล้วกด <b>ส่งเข้าเกม</b> ผู้เล่นที่ออนไลน์จะเห็นร้านใหม่ทันที' },
      { key: 'coupons', perm: 'shop', label: 'คูปองบูสต์', icon: 'ticket', desc: 'บูสต์ EXP / Gold และไอเทมเอฟเฟกต์ที่ขายเป็นวัน' },
      { key: 'season', perm: 'shop', label: 'Season Pass', icon: 'ticket', desc: 'ตั้งซีซันล่วงหน้าได้หลายเดือน — ถึงวันเริ่มเปิดเอง ถึงวันจบปิดเอง · บันทึกแล้วมีผลในเกมทันที' },
      { key: 'boxes', perm: 'shop', feature: 'custom-boxes', label: 'กล่องสุ่ม / แพ็ก', icon: 'box', desc: 'สร้างกล่องสุ่มหรือแพ็กที่ได้รับของครบทุกชิ้น ใส่รูป แล้วจัดราคาและเปิดขายในร้านค้า' },
      { key: 'daily-login', perm: 'shop', label: 'ล็อกอินรายวัน', icon: 'calendar', desc: 'ตั้งรางวัล Point / Cash / ไอเทมรายวัน และสั่งเปิดหน้าต่างดูตัวอย่างโดยไม่แจกซ้ำ' },
      { key: 'activity-pictures', perm: 'shop', label: 'รูปกิจกรรม', icon: 'gift', desc: 'ใส่รูปของแต่ละกิจกรรมที่ช่องในเมนู “กิจกรรม” ของเกม — เลือกรูปแล้วเห็นตัวอย่างช่องจริงก่อนบันทึก บันทึกแล้วผู้เล่นเห็นทันที' },
      { key: 'cumulative-topup', perm: 'shop', label: 'เติมเงินสะสม', icon: 'gift', desc: 'ตั้งขั้นยอดเติมสะสมและรางวัล Point / Cash / ไอเทมของแต่ละขั้น เปิด–ปิดกิจกรรม และตรวจยอดของผู้เล่น — บันทึกแล้วมีผลทันที' },
      { key: 'exp-schedule', perm: 'shop', label: 'ตารางคูณ EXP', icon: 'calendar', desc: 'ตั้งตัวคูณ EXP / Gold เป็นรายสัปดาห์ เลือกวันและเวลาเองได้ ถึงเวลาเปิดเอง หมดเวลาปิดเอง — บันทึกแล้วมีผลทันที' },
      { key: 'events', perm: 'shop', label: 'อีเวนต์', icon: 'calendar', desc: 'อีเวนต์เปิดและปิดเองตามช่วงเวลาที่ตั้ง — แก้เสร็จกด “ส่งเข้าเกม”' }] },
    { key: 'system', label: 'ระบบ', code: 'SYSTEM', icon: 'gear', tone: 't-teal', pages: [
      { key: 'account-mail', perm: 'mail-settings', label: 'อีเมลเซิร์ฟเวอร์', icon: 'message', desc: 'ตั้งค่า Resend หรือ Gmail ที่ใช้ส่งรหัสยืนยันทางอีเมล' },
      { key: 'community-links', perm: 'system', feature: 'community-links', label: 'ลิงก์ Discord', icon: 'message', desc: 'เปลี่ยนลิงก์ปุ่ม Discord บนคอมและมือถือ — บันทึกแล้วใช้ทันที' },
      { key: 'lobby-population', perm: 'system', feature: 'lobby-population', label: 'ผู้เล่นและห้องจำลอง', icon: 'players', desc: 'เปิด–ปิด ปรับจำนวน ชื่อ ยศ และรายละเอียดห้องจำลอง — บันทึกแล้วอัปเดตเข้าล็อบบี้อัตโนมัติ' },
      { key: 'maps', perm: 'system', feature: 'map-rotation', label: 'แมปของแต่ละโหมด', icon: 'battle', desc: 'เลือกว่าแต่ละโหมดเปิดให้เล่นแมปไหนบ้าง หรือปิดทั้งโหมด — แสดงเฉพาะแมปที่โหมดนั้นเล่นได้จริง บันทึกแล้วใช้กับห้องที่สร้างใหม่ทันที',
        tip: 'เลือก <b>โหมด</b> ทางซ้าย แล้วกดที่ <b>รูปแมป</b> เพื่อเปิด / ปิด (สีเต็ม = เปิด, สีเทา = ปิด) · โหมดอาวุธพิเศษใช้แมปตามโหมดหลักได้ · เสร็จแล้วกด <b>บันทึกและใช้ทันที</b>' },
      { key: 'servers', perm: 'system', label: 'เซิร์ฟเวอร์', icon: 'server', desc: 'เปิด/ปิดเซิร์ฟเวอร์ จำนวนผู้เล่น และห้องของช่อง' },
      { key: 'asset-source', perm: 'system', feature: 'asset-source', label: 'แหล่งโหลด Assets', icon: 'online', desc: 'เลือกให้ผู้เล่นโหลดไฟล์เกมจากเครื่องนี้ จาก R2 หรือผสม — ใช้กับการเปิดหน้าเกมครั้งถัดไป' },
      { key: 'match-transport', perm: 'system', feature: 'match-transport', label: 'การเชื่อมต่อแมตช์', icon: 'online', desc: 'เลือก WebRTC, WebSocket หรือ WebRTC พร้อม WebSocket สำรอง — ใช้กับแมตช์ใหม่' },
      { key: 'gm-controls', perm: ['system','rooms','give'], label: 'ควบคุม GM', icon: 'shield', desc: 'ผู้สังเกตการณ์ กล้อง กติกาห้อง บอตทดสอบ และ Cash ตามทีม — ใช้ผ่าน Panel เท่านั้น' },
      { key: 'rules', perm: 'system', label: 'กติกาเซิร์ฟเวอร์', icon: 'gear', desc: 'รางวัลสูงสุดต่อแมตช์ แคลน ปิง และความยาวชื่อ — บันทึกแล้วมีผลทันที' },
      { key: 'showroom', perm: 'system', label: 'ฉากล็อบบี้', icon: 'flag', desc: 'เลือกฉากพื้นหลังจากภาพตัวอย่าง — ใช้กับล็อบบี้ของผู้เล่นทุกคน' },
      { key: 'name-colors', perm: 'system', feature: 'name-colors', label: 'สีชื่อ & ยศ Discord', icon: 'star', desc: 'จัดการหมวดหมู่ สีชื่อ แพตเทิร์น และยศ Discord ที่เชื่อมกัน · ดึงชื่อยศทันทีได้โดยไม่ต้องรีเซิร์ฟ' },
      { key: 'top-donate-welcome', perm: 'system', feature: 'top-donate-welcome', label: 'ประกาศท็อปโดเนท', icon: 'trophy', desc: 'ประกาศกลางจอเมื่อท็อปเติมเงิน 1–3 เข้าเซิร์ฟ · เลือกแบบ A–D ของแต่ละอันดับ เปิด/ปิด และเวลาประกาศซ้ำ — บันทึกแล้วใช้ทันที' },
      { key: 'death-animations', perm: 'system', label: 'อนิเมชันการตาย', icon: 'battle', desc: 'ดูวิดีโอท่าตาย เปิดหรือปิดแต่ละท่า — เก็บคลิปต้นฉบับทั้งหมดไว้' },
      { key: 'scoreboard', perm: 'system', label: 'Scoreboard', icon: 'trophy', desc: 'เลือกหน้าตาหน้าผลการแข่งขันหลังจบแมตช์ — ต้นฉบับ หรือแบบ A ถึง D ใช้กับผู้เล่นทุกคน' },
      { key: 'ranks', perm: 'system', label: 'ตารางยศ', icon: 'star', desc: 'EXP ที่ต้องใช้ในแต่ละยศ Gold และของที่ได้ตอนเลื่อนยศ' },
      { key: 'logs', perm: 'logs', label: 'ประวัติการทำงาน GM', icon: 'history', desc: 'ทุกอย่างที่ทำผ่านหน้านี้ถูกบันทึกไว้ ค้นหาและกรองได้' },
      { key: 'gms', perm: 'owner', label: 'ผู้ใช้ GM', icon: 'key', desc: 'สร้างบัญชีให้ GM คนอื่น กำหนดว่าแต่ละคนทำอะไรได้บ้าง เปลี่ยนรหัส หรือลบทิ้ง — เฉพาะบัญชีเจ้าของ' }] }
  ];
  /** whether this GM has the right (the owner has all) */
  const can = perm => !!state.me && (state.me.owner || (perm !== 'owner' && state.me.perms.includes(perm)));
  // Static files update before the running backend; expose new pages only when that backend supports them.
  const pageAllowed = pg => (!pg.feature || state.me?.features?.includes(pg.feature)) && (!pg.perm || (Array.isArray(pg.perm) ? pg.perm.some(can) : can(pg.perm)));
  /** old addresses -> new ones */
  const MOVED = {
    dashboard: 'home', top: 'players/top', starter: 'give/starter', rooms: 'care/rooms', announce: 'care/announce', bans: 'care/bans',
    reports: 'care/reports', bugs: 'care/bugs', events: 'shop/events', servers: 'system/servers', settings: 'system/rules', ranks: 'system/ranks', logs: 'system/logs', codes: 'home', gacha: 'home'
  };
  const pages = {};

  /** the side menu: only the pages this GM may open (a section with none is left out) */
  function drawNav() {
    $('#sidenav').innerHTML = '<div class="nav-instance"><span class="instance-mark">PB</span><div><b>Point Blank</b><small>Web Server</small></div></div>' + SECTIONS.map(s => {
      const list = s.pages.filter(pageAllowed);
      return list.length ? `<div class="nav-sec">${icon(s.icon)}<b>${esc(s.label)}</b><code>${s.code}</code></div>
        ${list.map(p => `<a href="#/${s.key}/${p.key}" data-nav="${s.key}/${p.key}">${icon(p.icon)}<span>${esc(p.label)}</span></a>`).join('')}` : '';
    }).join('') + `<div class="nav-foot">HOST ${esc(location.host)}<br>PB ADMIN · UI adapted from txAdmin</div>`;
  }
  const crumb = (...parts) => {
    $('#crumb').innerHTML = parts.map((p, i) => (i === parts.length - 1 ? `<b>${esc(p)}</b>` : `${esc(p)}<span class="sep">/</span>`)).join('');
  };
  const markNav = key => $$('#sidenav a').forEach(a => a.classList.toggle('on', a.dataset.nav === key));

  function route() {
    if (!state.me) return;
    state.cleanups.splice(0).forEach(dispose => dispose());
    state.timers.forEach(clearInterval);
    state.timers = [];
    const [path, query = ''] = location.hash.replace(/^#\/?/, '').split('?');
    const params = new URLSearchParams(query);
    let parts = path.split('/').filter(Boolean);
    if (!parts.length) parts = ['home'];
    if (parts[0] === 'reports' && params.get('tab') === 'bugs') parts = ['care', 'bugs'];
    else if (parts[0] === 'shop' && params.get('tab') === 'coupons') parts = ['shop', 'coupons'];
    else if (parts[0] === 'settings' && params.get('tab') === 'ranks') parts = ['system', 'ranks'];
    else if (parts[0] === 'give' && !parts[1]) parts = ['give', 'send'];
    else if (MOVED[parts[0]]) { location.replace('#/' + MOVED[parts[0]]); return; }
    $('#meMenu').classList.add('hidden');
    $('#app').classList.remove('nav-open');
    view.onclick = null; view.onchange = null; view.oninput = null;
    window.scrollTo(0, 0);
    if (parts[0] === 'player') {
      markNav('players/list');
      crumb('ผู้เล่น', 'ข้อมูลผู้เล่น');
      document.title = 'ผู้เล่น · PB Admin';
      if (!can('players')) { view.innerHTML = noRight(); return; }
      view.innerHTML = loading;
      Promise.resolve(pages.player({ el: view, params, parts })).catch(e => { view.innerHTML = `<div class="err-box">${esc(e.message)}</div>`; });
      return;
    }
    const sec = SECTIONS.find(s => s.key === parts[0]) || SECTIONS[0];
    const pg = sec.pages.find(p => p.key === parts[1]) || sec.pages.find(p => p.key === 'overview') || sec.pages[0];
    markNav(`${sec.key}/${pg.key}`);
    crumb(sec.label, pg.label);
    document.title = `${pg.label} · PB Admin`;
    view.innerHTML = `<div class="intro"><div class="words"><div class="eyebrow">${sec.code}${sec.pages.length > 1 ? ` / ${esc(pg.key)}` : ''}</div><h1>${esc(pg.label)}</h1><p>${esc(pg.desc)}</p></div>
        <div class="acts" id="acts"></div></div>
      ${pg.tip ? tip(pg.tip) : ''}<div id="pg">${loading}</div>`;
    const el = $('#pg');
    const fn = pages[`${sec.key}/${pg.key}`];
    if (!pageAllowed(pg)) { el.innerHTML = noRight(pg.perm === 'owner'); return; }
    if (!fn) { el.innerHTML = empty('หน้านี้ยังไม่พร้อม', 'alert'); return; }
    Promise.resolve(fn({ el, acts: $('#acts'), params, parts })).catch(e => { el.innerHTML = `<div class="err-box">${esc(e.message)}</div>`; });
  }
  window.addEventListener('hashchange', route);
  const noRight = ownerOnly => empty(ownerOnly ? 'หน้านี้ใช้ได้เฉพาะบัญชีเจ้าของ' : 'คุณยังไม่มีสิทธิ์เข้าหน้านี้ — ขอให้เจ้าของเพิ่มสิทธิ์ให้ที่หน้า “ผู้ใช้ GM”', 'key');

  /** keeps the address in step with an in-page choice without re-running the page */
  const setQuery = (path, query) => history.replaceState(null, '', `#/${path}${query ? '?' + query : ''}`);
  /** a click on a row with data-player opens that player (not on links / buttons / inputs inside it) */
  const goPlayer = e => {
    if (e.target.closest('a,button,input,select,label')) return false;
    const row = e.target.closest('[data-player]');
    if (row) { location.hash = `#/player/${row.dataset.player}`; return true; }
    return false;
  };

  // ------------------------------------------------------------------ shared with the page files

  window.GM = {
    R, A, $, $$, view, state, api, esc, fmt, dt, toLocalInput, fromLocalInput, nowLocal, debounce, toast, act, modal, formModal, copyText, every, busyTyping,
    icon, card, tip, numBox, tiles, empty, loading, switchBox, seg, tag, charaHp, tbl, rankIcon, CATS, catName, itemName, itemPic, itemSearch, itemGrant, playerPicker, VARIANTS,
    loginText, whereText, accessTag, statusTags, playerName, who, itemState, logTable, ACTIONS, REPORT_TYPES, uptime, refreshStatus, applyPending,
    setQuery, goPlayer, route, can,
    onPageLeave: dispose => state.cleanups.push(dispose),
    page: (key, fn) => { pages[key] = fn; }
  };

  // ------------------------------------------------------------------ boot (after the page files registered their pages)

  window.addEventListener('DOMContentLoaded', async () => {
    try {
      const session = await api('/api/session');
      await onLogin(session);
    } catch (e) {
      showLogin();
    }
  });
})();
