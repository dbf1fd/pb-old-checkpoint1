'use strict';
// [RECRIADO] Dedicated payment permission, live settings, and evidence-based reconciliation.
// Layout redesigned 2026-11-25: four status tiles, three tabs (channels / rate / history), one card per channel with its own
// settings, and a save bar that appears only while there are unsaved changes. Every setting, endpoint and action is the same as before.
(() => {
  const G = window.GM, { $, $$, api, esc, fmt, dt, act, toast, can, formModal, icon } = G;
  const currency = value => value === 'diamonds' ? 'Diamond' : 'Cash';
  const baht = value => (value / 100).toLocaleString('en-US', { maximumFractionDigits: 2 });
  const statuses = { processing: 'กำลังรับเงิน', review: 'รอตรวจสอบ', credited: 'เติมสำเร็จ', rejected: 'ไม่พบยอดเข้า' };
  const statusTone = { processing: 'amber', review: 'amber', credited: 'green', rejected: 'red' };
  const channels = [['truewallet','ซอง TrueMoney (ผ่าน OSXPAY)'],['promptpay','พร้อมเพย์ QR'],['slip','โอนธนาคาร + เช็กสลิป'],['usdt','USDT (BEP-20)'],['bnb','BNB (BSC)'],['sol','SOL (Solana)'],['direct','ซอง TrueMoney (เชื่อมตรง แบบเดิม)']];
  const channelName = id => (channels.find(c => c[0] === id) || [0, id || 'ซอง TrueMoney (เชื่อมตรง แบบเดิม)'])[1];
  const PAGE = 12;
  // ---- daily closing windows (2026-12-04): a channel stops taking NEW orders between two Bangkok times and opens again by itself ----
  const channelIds = channels.map(c => c[0]);
  const timeOk = /^([01]\d|2[0-3]):[0-5]\d$/;
  const minutesOf = t => Number(t.slice(0, 2)) * 60 + Number(t.slice(3, 5));
  /** The time the channel opens again while its window is closing it, else null. Same rule as the server (web-client/src/shared/topup.ts). */
  const closedUntil = s => {
    if (!s || !s.enabled || !timeOk.test(s.from) || !timeOk.test(s.to)) return null;
    const from = minutesOf(s.from), to = minutesOf(s.to); if (from === to) return null;
    const minute = Math.floor(((Date.now() + 7 * 3600000) % 86400000) / 60000);
    return (from < to ? minute >= from && minute < to : minute >= from || minute < to) ? s.to : null;
  };
  const spanText = s => { const d = (minutesOf(s.to) - minutesOf(s.from) + 1440) % 1440, h = Math.floor(d / 60), m = d % 60; return [h ? `${h} ชม.` : '', m ? `${m} นาที` : ''].filter(Boolean).join(' '); };
  G.page('shop/topup', async ({ el, acts }) => {
    // This file is served straight from disk, so it can reach the browser before the game server restarts onto matching code.
    const defaultWindow = () => ({ enabled:false, from:'23:00', to:'01:00' });
    const withDefaults = c => ({ slipAccount:'', slipReceiver:'', promptpayId:'', ...c, channels:{ truewallet:false, promptpay:false, slip:false, usdt:false, bnb:false, sol:false, direct:true, ...c.channels },
      schedules:Object.fromEntries(channelIds.map(id => [id, { ...defaultWindow(), ...(c.schedules && c.schedules[id]) }])) });
    let saved = await api('/api/topup'), cfg = withDefaults(structuredClone(saved.config)), dirty = false, alive = true;
    const oldServer = !saved.config.channels;
    const legacyBody = ({ channels, slipAccount, slipReceiver, ...rest }) => rest;
    // The saved number arrives only from a server that already has direct PromptPay. An older one refuses the extra field.
    const hasPromptpay = 'promptpayId' in saved.config;
    const beforePromptpay = ({ promptpayId, ...rest }) => rest;
    // The same for the closing windows: a server from before them refuses the extra field, so the windows stay off until it restarts.
    const hasWindows = 'schedules' in saved.config;
    const withoutWindows = ({ schedules, ...rest }) => rest;
    const body = c => hasWindows ? c : withoutWindows(c);
    let tab = 'channels', histPage = 1, viewRows = [], allRows = null, connAt = 0;
    G.onPageLeave(() => { alive = false; });
    acts.innerHTML = '<span class="hint" data-topup-dirty>บันทึกแล้วใช้ทันที</span><button class="btn go" data-topup-save>บันทึกและใช้ทันที</button>';
    const note = (text, bad) => { const box = $('[data-topup-note]', el); if (box) { box.textContent = text; box.style.color = bad ? 'var(--warn)' : ''; } };
    const touch = () => {
      dirty = true; $('[data-topup-dirty]', acts).textContent = 'มีการแก้ไขที่ยังไม่บันทึก';
      const bar = $('[data-savebar]', el); if (bar) bar.classList.remove('hidden');
      note('ผู้เล่นจะเห็นการเปลี่ยนแปลงหลังกดบันทึก', true); refreshReady();
    };

    // ---- readiness of each channel, from what is typed now and what the server already holds ----
    const keyOk = () => !!saved.osxKeySet;
    const readiness = id => {
      if (oldServer) return ['amber', 'รอรีสตาร์ตเซิร์ฟเวอร์'];
      switch (id) {
        case 'promptpay':
          if (!hasPromptpay) return ['amber', 'รอรีสตาร์ตเซิร์ฟเวอร์'];
          if (!/^(0\d{9}|\d{13}|\d{15})$/.test(cfg.promptpayId)) return ['amber', 'ใส่เลขพร้อมเพย์'];
          return saved.promptpayKeySet ? ['green', 'พร้อมใช้'] : ['amber', 'ยังไม่มีคีย์ตรวจยอดในเซิร์ฟเวอร์'];
        case 'truewallet': return !keyOk() ? ['amber', 'ต้องใส่ OSXPAY Key'] : /^0[689]\d{8}$/.test(cfg.mobile) ? ['green', 'พร้อมใช้'] : ['amber', 'ใส่เบอร์ TrueMoney'];
        case 'slip': return !keyOk() ? ['amber', 'ต้องใส่ OSXPAY Key'] : cfg.slipAccount && cfg.slipReceiver ? ['green', 'พร้อมใช้'] : ['amber', 'ใส่บัญชีและชื่อผู้รับ'];
        case 'direct': return /^0[689]\d{8}$/.test(cfg.mobile) ? ['green', 'พร้อมใช้'] : ['amber', 'ใส่เบอร์ TrueMoney'];
        default: return keyOk() ? ['green', 'พร้อมใช้'] : ['amber', 'ต้องใส่ OSXPAY Key'];
      }
    };
    // A channel that is ready but inside its closing window shows as amber with the time it opens again.
    const ready = id => { const r = readiness(id), until = closedUntil(cfg.schedules[id]); return r[0] === 'green' && until ? ['amber', `ปิดตามเวลา · เปิด ${until} น.`] : r; };
    const readyTag = id => { const [tone, text] = ready(id); return `<span class="tag ${tone}" data-ready="${id}">${esc(text)}</span>`; };
    const shortName = c => c[1].replace(/ \(.*\)$/, '') + (closedUntil(cfg.schedules[c[0]]) ? ' (ปิดตามเวลา)' : '');
    function refreshReady() {
      $$('[data-ready]', el).forEach(t => { const [tone, text] = ready(t.dataset.ready); t.className = `tag ${tone}`; t.textContent = text; });
      refreshWindows();
      const on = channels.filter(([id]) => cfg.channels[id]);
      const count = $('[data-open-count]', el), names = $('[data-open-names]', el), state = $('[data-master-state]', el);
      if (count) count.textContent = `${on.length} ช่อง`;
      if (names) names.textContent = on.length ? on.map(shortName).join(' · ') : 'ยังไม่ได้เปิดช่องใด';
      if (state) { state.textContent = cfg.enabled ? 'เปิดรับเงิน' : 'ปิดรับเงิน'; state.className = `big ${cfg.enabled ? 'on' : 'off'}`; }
      const warn = $('[data-master-warn]', el); if (warn) warn.classList.toggle('hidden', cfg.enabled || !on.length);
    }

    // ---- closing window of one channel: a switch and two times; the line below says what it does right now ----
    const windowBlock = (id, compact) => { const s = cfg.schedules[id], off = !hasWindows || oldServer;
      return `<div class="tp-sched${compact ? ' compact' : ''}${s.enabled ? '' : ' off'}" data-sched="${id}">
        <div class="tp-sched-head"><span>${icon('history')}ปิดตามเวลา<small>เปิดกลับเองทุกวัน</small></span>${G.switchBox(s.enabled, `data-sched-on="${id}" aria-label="ปิดตามเวลา ${esc(channelName(id))}" ${off ? 'disabled' : ''}`)}</div>
        <div class="tp-sched-body"><label class="field"><span>ปิดตั้งแต่</span><input type="time" data-sched-from="${id}" value="${esc(s.from)}" ${off ? 'disabled' : ''}></label><label class="field"><span>เปิดอีกครั้ง</span><input type="time" data-sched-to="${id}" value="${esc(s.to)}" ${off ? 'disabled' : ''}></label></div>
        <small class="tp-sched-state" data-sched-state="${id}"></small></div>`; };
    function refreshWindows() {
      for (const id of channelIds) {
        const s = cfg.schedules[id], box = $(`[data-sched="${id}"]`, el), line = $(`[data-sched-state="${id}"]`, el); if (!box || !line) continue;
        box.classList.toggle('off', !s.enabled);
        $$('input[type=time]', box).forEach(f => { f.disabled = !hasWindows || oldServer || !s.enabled; });
        const until = closedUntil(s); let text = 'ไม่ได้ตั้งเวลา เปิดรับตลอดเวลา', tone = '';
        if (!hasWindows || oldServer) { text = 'ใช้ได้หลังรีสตาร์ตเซิร์ฟเวอร์'; tone = 'warn'; }
        else if (s.enabled && (!timeOk.test(s.from) || !timeOk.test(s.to))) { text = 'ใส่เวลาให้ครบทั้งสองช่อง'; tone = 'bad'; }
        else if (s.enabled && s.from === s.to) { text = 'เวลาเริ่มปิดกับเวลาเปิดต้องไม่ตรงกัน'; tone = 'bad'; }
        else if (s.enabled) { text = `ปิดทุกวัน ${s.from}–${s.to} น. (${spanText(s)}) · ${until ? `ตอนนี้ปิดอยู่ เปิดอีก ${until} น.` : 'ตอนนี้เปิดอยู่'}`; tone = until ? 'warn' : 'ok'; }
        line.textContent = text; line.className = `tp-sched-state ${tone}`;
        const tag = $(`[data-sched-tag="${id}"]`, el); if (tag) { tag.textContent = until ? `ปิดถึง ${until} น.` : ''; tag.classList.toggle('hidden', !until); }
      }
    }
    const input = (label, key, value, extra = '', help = '') => `<label class="field"><span>${label}</span><input data-setting="${key}" value="${esc(value)}" ${extra}>${help ? `<small>${help}</small>` : ''}</label>`;
    const chHead = (id, ico, name, sub) => `<header class="tp-ch-h"><span class="tp-ico">${icon(ico)}</span><div class="tp-ch-t"><div class="tp-ch-line"><b>${name}</b>${readyTag(id)}</div><small>${sub}</small></div>${G.switchBox(cfg.channels[id], `data-channel="${id}" aria-label="เปิดช่องทาง ${esc(name)}" ${oldServer ? 'disabled' : ''}`)}</header>`;
    const mobileOk = /^0[689]\d{8}$/;

    function draw() {
      const on = channels.filter(([id]) => cfg.channels[id]);
      el.innerHTML = `${oldServer ? '<p class="err-box">เซิร์ฟเวอร์ยังไม่ได้รีสตาร์ตมาใช้ระบบ OSXPAY ตอนนี้ตั้งค่าได้เฉพาะระบบซองแบบเดิม</p>' : ''}
      <div class="tp-tiles">
        <div class="tp-tile"><span class="lbl">ระบบเติมเงิน (สวิตช์หลัก)</span><div class="tp-tile-row"><b data-master-state class="big ${cfg.enabled ? 'on' : 'off'}">${cfg.enabled ? 'เปิดรับเงิน' : 'ปิดรับเงิน'}</b>${G.switchBox(cfg.enabled, 'data-setting="enabled" aria-label="เปิดระบบเติมเงินทั้งหมด"')}</div><small class="hidden tp-warn" data-master-warn>สวิตช์หลักปิดอยู่ ผู้เล่นจะยังไม่เห็นช่องทางที่เปิดไว้</small></div>
        <div class="tp-tile"><span class="lbl">ช่องทางที่เปิดอยู่</span><b data-open-count class="big">${on.length} ช่อง</b><small data-open-names>${on.length ? on.map(c => esc(shortName(c))).join(' · ') : 'ยังไม่ได้เปิดช่องใด'}</small></div>
        <div class="tp-tile"><span class="lbl">การเชื่อมต่อ OSXPAY / ธนาคาร</span><div class="tp-tile-row"><span class="tag" data-conn-state>${oldServer ? 'ใช้ไม่ได้' : 'กำลังตรวจ…'}</span><button type="button" class="btn sm" data-osx-check ${oldServer ? 'disabled' : ''}>${icon('refresh')}ตรวจใหม่</button></div><small data-conn-text>${oldServer ? 'ต้องรีสตาร์ตเซิร์ฟเวอร์ก่อน' : 'กำลังตรวจการเชื่อมต่อ…'}</small></div>
        <div class="tp-tile"><span class="lbl">วันนี้</span><b class="big" data-today-count>—</b><small data-today-detail>กำลังโหลดประวัติ…</small></div>
      </div>
      <div class="seg tp-tabs" role="tablist">${[['channels','ช่องทางรับเงิน'],['rate','เรทและขีดจำกัด'],['history','ประวัติเติมเงิน']].map(([k, l]) => `<button type="button" role="tab" data-tab="${k}" class="${k === tab ? 'on' : ''}">${l}${k === 'history' ? ' <span class="n" data-hist-n></span>' : ''}</button>`).join('')}</div>

      <section data-pane="channels" class="${tab === 'channels' ? '' : 'hidden'}">
        <div class="tp-grid">
          <article class="tp-card tp-primary">${chHead('promptpay', 'coin', 'พร้อมเพย์ QR', 'ผู้เล่นสแกนจ่าย ระบบตรวจยอดกับธนาคารให้เอง')}
            <div class="tp-card-b">${input('เลขพร้อมเพย์ที่รับเงิน', 'promptpayId', cfg.promptpayId, `inputmode="numeric" maxlength="15" autocomplete="off" placeholder="เบอร์ 10 หลัก หรือเลข 13/15 หลัก" ${hasPromptpay ? '' : 'disabled'}`, !hasPromptpay ? 'ใช้ได้หลังรีสตาร์ตเซิร์ฟเวอร์' : 'ระบบเติมเศษสตางค์ให้แต่ละรายการ เพื่อแยกว่าใครโอน (ผู้เล่นเห็นยอดมีเศษเล็กน้อย)')}
            <p class="tp-note">${!hasPromptpay ? '' : saved.promptpayKeySet ? 'คีย์ตรวจยอดตั้งไว้ในเซิร์ฟเวอร์แล้ว' : 'ยังไม่ได้ใส่คีย์ตรวจยอดในเซิร์ฟเวอร์ ผู้เล่นจะยังไม่เห็นช่องทางนี้'}</p>${windowBlock('promptpay')}</div></article>
          <article class="tp-card">${chHead('truewallet', 'gift', 'ซอง TrueMoney', 'ผู้เล่นส่งลิงก์ซอง รับผ่าน OSXPAY')}
            <div class="tp-card-b">${input('เบอร์ TrueMoney ผู้รับเงิน', 'mobile', cfg.mobile, 'type="tel" inputmode="tel" maxlength="10" autocomplete="off" placeholder="เบอร์ 10 หลัก"', 'ช่องซองแบบเดิม (เชื่อมตรง) ใช้เบอร์เดียวกันนี้')}${windowBlock('truewallet')}</div></article>
          <article class="tp-card">${chHead('slip', 'ticket', 'โอนธนาคาร + เช็กสลิป', 'ผู้เล่นเลือกยอดเต็มบาท แล้วโอนและแนบสลิปภายใน 5 นาที (เกินแล้วยกเลิกเอง) ตรวจสลิปผ่าน slip2try')}
            <div class="tp-card-b tp-two">${input('บัญชีที่แสดงให้ผู้เล่น', 'slipAccount', cfg.slipAccount, 'maxlength="160" placeholder="เช่น KBANK 123-4-56789-0 ชื่อบัญชี"')}${input('ชื่อผู้รับที่ต้องตรงในสลิป', 'slipReceiver', cfg.slipReceiver, 'maxlength="80" placeholder="ชื่อจริง ไม่ต้องมีคำนำหน้า เช่น สมชาย"')}${windowBlock('slip')}</div></article>
          <article class="tp-card">
            <header class="tp-ch-h"><span class="tp-ico">${icon('chart')}</span><div class="tp-ch-t"><div class="tp-ch-line"><b>คริปโต</b>${readyTag('usdt')}</div><small>กระเป๋าตั้งค่าในเว็บ OSXPAY</small></div></header>
            <div class="tp-card-b tp-crypto">${[['usdt', 'USDT (BEP-20)'], ['bnb', 'BNB (BSC)'], ['sol', 'SOL (Solana)']].map(([id, name]) => `<div class="tp-coin"><div class="tp-line"><span>${name}<span class="tag amber hidden" data-sched-tag="${id}"></span></span>${G.switchBox(cfg.channels[id], `data-channel="${id}" aria-label="เปิดช่องทาง ${name}" ${oldServer ? 'disabled' : ''}`)}</div>${windowBlock(id, true)}</div>`).join('')}</div></article>
          <article class="tp-card">${chHead('direct', 'shield', 'ซอง TrueMoney แบบเดิม', 'เชื่อมตรงกับเว็บซองของขวัญ ไม่ผ่าน OSXPAY')}
            <div class="tp-card-b"><div class="row"><button type="button" class="btn" data-connection>ตรวจการเชื่อมต่อ TrueMoney</button><small class="muted" data-connection-result>ตรวจได้โดยไม่รับซองหรือโอนเงิน</small></div>${windowBlock('direct')}</div></article>
          <article class="tp-card">
            <header class="tp-ch-h"><span class="tp-ico">${icon('key')}</span><div class="tp-ch-t"><div class="tp-ch-line"><b>OSXPAY API Key</b><span class="tag ${saved.osxKeySet ? 'green' : 'amber'}">${saved.osxKeySet ? 'ตั้งค่าแล้ว' : 'ยังไม่ได้ตั้งค่า'}</span></div><small>ใช้กับซอง TrueMoney, โอน+สลิป และคริปโต</small></div></header>
            <div class="tp-card-b"><div class="tp-keyrow"><label class="field"><span class="sr">คีย์ใหม่</span><input data-osx-key type="password" autocomplete="off" maxlength="128" placeholder="วางคีย์ใหม่ที่นี่ (ระบบไม่แสดงคีย์ที่บันทึกแล้วอีก)"></label><button type="button" class="btn" data-osx-save ${oldServer ? 'disabled' : ''}>ตรวจและบันทึกคีย์</button></div><small class="muted" data-osx-result></small></div></article>
        </div>
      </section>

      <section data-pane="rate" class="${tab === 'rate' ? '' : 'hidden'}">
        <div class="tp-grid tp-grid-rate">
          <article class="tp-card"><header class="tp-ch-h"><span class="tp-ico">${icon('coin')}</span><div class="grow"><b>เรทเติมเงิน</b><small>ผู้เล่นจ่ายกี่บาท ได้เครดิตเท่าไร</small></div></header>
            <div class="tp-card-b tp-two"><label class="field tp-span"><span>เงินเกมที่ผู้เล่นจะได้รับ</span><select data-setting="currency"><option value="diamonds" ${cfg.currency === 'diamonds' ? 'selected' : ''}>Diamond</option><option value="cash" ${cfg.currency === 'cash' ? 'selected' : ''}>Cash</option></select></label>
            ${input('จำนวนเงินบาทของเรท', 'rateSatang', cfg.rateSatang / 100, 'type="number" min="0.01" step="0.01" max="100000"')}
            ${input('จำนวนเครดิตที่ให้ตามเรท', 'rateCredits', cfg.rateCredits, 'type="number" min="1" step="1" max="1000000"')}</div>
            <div class="tp-ex" data-example></div></article>
          <article class="tp-card"><header class="tp-ch-h"><span class="tp-ico">${icon('shield')}</span><div class="grow"><b>ขีดจำกัดต่อรายการ</b><small>ใช้กับทุกช่องทาง</small></div></header>
            <div class="tp-card-b tp-two">${input('ยอดขั้นต่ำ (บาท)', 'minSatang', cfg.minSatang / 100, 'type="number" min="0.01" step="0.01" max="100000"')}${input('ยอดสูงสุด (บาท)', 'maxSatang', cfg.maxSatang / 100, 'type="number" min="0.01" step="0.01" max="100000"')}</div>
            <details class="tp-help"><summary>ข้อควรรู้เรื่องเรทและค่าธรรมเนียม</summary><ul>
              <li>เรทใหม่ใช้กับรายการใหม่เท่านั้น รายการเดิมคงเรทที่ผู้เล่นยืนยันไว้</li>
              <li>เศษเครดิตปัดลง</li>
              <li>ค่าธรรมเนียมที่ TrueMoney เรียกเก็บเป็นต้นทุนของบัญชีรับเงิน ระบบไม่หักเพิ่มจากเครดิตผู้เล่น</li>
              <li>ซองแบบเดิมใช้เว็บซองของขวัญโดยตรง หากผู้ให้บริการปฏิเสธหรือผลไม่ชัดเจน รายการจะรอตรวจสอบและไม่รับซ้ำอัตโนมัติ</li></ul></details></article>
        </div>
      </section>

      <section data-pane="history" class="tp-ledger ${tab === 'history' ? '' : 'hidden'}">
        <div class="tp-stats" data-stats></div>
        <div class="card"><div class="tp-tools row"><div class="grow row"><select data-status aria-label="สถานะ"><option value="">ทุกสถานะ</option>${Object.entries(statuses).map(([k,v])=>`<option value="${k}">${v}</option>`).join('')}</select><input data-owner inputmode="numeric" placeholder="UID ผู้เล่น" aria-label="UID ผู้เล่น"></div><button class="btn" data-load>${icon('refresh')}โหลดประวัติ</button></div><div data-history></div></div>
      </section>

      <div class="savebar tp-savebar ${dirty ? '' : 'hidden'}" data-savebar><b>มีการแก้ไขที่ยังไม่บันทึก</b><span class="grow hint" data-topup-note></span><button type="button" class="btn plain" data-topup-revert>ยกเลิกการแก้ไข</button><button type="button" class="btn go" data-topup-save-here>บันทึกและใช้ทันที</button></div>`;

      $$('[data-setting]', el).forEach(field => {
        field.oninput = () => { const k = field.dataset.setting;
          cfg[k] = field.type === 'checkbox' ? field.checked : ['rateSatang','minSatang','maxSatang'].includes(k) ? Math.round(Number(field.value) * 100) : k === 'rateCredits' ? Number(field.value) : field.value.trim();
          touch(); example();
        };
      });
      $$('[data-channel]', el).forEach(field => { field.onchange = () => { cfg.channels[field.dataset.channel] = field.checked; touch(); }; });
      $$('[data-sched-on]', el).forEach(field => { field.onchange = () => { cfg.schedules[field.dataset.schedOn].enabled = field.checked; touch(); }; });
      $$('[data-sched-from]', el).forEach(field => { field.oninput = () => { cfg.schedules[field.dataset.schedFrom].from = field.value; touch(); }; });
      $$('[data-sched-to]', el).forEach(field => { field.oninput = () => { cfg.schedules[field.dataset.schedTo].to = field.value; touch(); }; });
      $$('[data-tab]', el).forEach(button => button.onclick = () => {
        tab = button.dataset.tab;
        $$('[data-tab]', el).forEach(b => b.classList.toggle('on', b === button));
        $$('[data-pane]', el).forEach(p => p.classList.toggle('hidden', p.dataset.pane !== tab));
      });
      const osxResult = (text, ok) => { const box = $('[data-osx-result]', el); if (box) { box.textContent = text; box.style.color = ok ? 'var(--ok)' : 'var(--warn)'; } };
      $('[data-osx-save]', el).onclick = async e => {
        const field = $('[data-osx-key]', el);
        if (!field.value.trim()) { toast('วาง API Key ก่อนบันทึก', true); return; }
        const result = await act(e.currentTarget, () => api('/api/topup/osx-key', { method:'POST', body:{ key:field.value.trim() } }));
        field.value = '';
        if (result && alive) { osxResult(result.message, true); saved.osxKeySet = true; refreshReady(); void checkConn(); }
      };
      $('[data-osx-check]', el).onclick = () => void checkConn(true);
      $('[data-topup-save-here]', el).onclick = save;
      $('[data-topup-revert]', el).onclick = () => { cfg = withDefaults(structuredClone(saved.config)); dirty = false; $('[data-topup-dirty]', acts).textContent = 'บันทึกแล้วใช้ทันที'; draw(); };
      $('[data-load]', el).onclick = e => act(e.currentTarget, () => loadHistory());
      $('[data-connection]', el).onclick = async e => {
        const button = e.currentTarget; button.disabled = true;
        try { const result = await api('/api/topup/connection'); if (alive) { const out = $('[data-connection-result]', el); out.textContent = result.message; out.style.color = result.available ? 'var(--ok)' : 'var(--warn)'; } }
        catch (error) { toast(error.message, true); } finally { if (button.isConnected) button.disabled = false; }
      };
      $('[data-status]', el).onchange = () => void loadHistory().catch(e => toast(e.message, true));
      refreshReady(); example();
      if (allRows) { renderStats(); renderTable(); } else void loadHistory().catch(e => toast(e.message, true));
      if (Date.now() - connAt > 20000) void checkConn(); else if (lastConn) showConn(lastConn);
    }

    let lastConn = null;
    function showConn(r) {
      lastConn = r;
      const state = $('[data-conn-state]', el), text = $('[data-conn-text]', el);
      if (state) { state.className = `tag ${r.available ? 'green' : 'red'}`; state.textContent = r.available ? 'ปกติ' : 'ผิดปกติ'; }
      if (text) { text.textContent = r.message; }
      osxResultSafe(r);
    }
    function osxResultSafe(r) { const box = $('[data-osx-result]', el); if (box && !box.textContent) { box.textContent = r.message; box.style.color = r.available ? 'var(--ok)' : 'var(--warn)'; } }
    async function checkConn(manual) {
      if (oldServer) return;
      connAt = Date.now();
      const state = $('[data-conn-state]', el), button = $('[data-osx-check]', el);
      if (state) { state.className = 'tag'; state.textContent = 'กำลังตรวจ…'; }
      if (button) button.disabled = true;
      try { const r = await api('/api/topup/osx-connection'); if (alive) showConn(r); }
      catch (error) { if (alive) showConn({ available: false, message: error.message }); if (manual) toast(error.message, true); }
      finally { if (button && button.isConnected) button.disabled = false; }
    }

    function example() {
      const box = $('[data-example]', el); if (!box) return;
      const n = cfg.rateSatang > 0 ? Math.floor(10000 * cfg.rateCredits / cfg.rateSatang) : 0;
      box.innerHTML = `<span>ตัวอย่าง</span><b>100 บาท → ${fmt(n)} ${currency(cfg.currency)}</b><small>เรทที่ตั้ง: ${baht(cfg.rateSatang)} บาท → ${fmt(cfg.rateCredits)} ${currency(cfg.currency)}</small>`;
    }

    // ---- history ----
    function renderStats() {
      const rows = allRows || [], today = new Date().toDateString();
      const mine = rows.filter(r => new Date(r.createdAt).toDateString() === today);
      const ok = mine.filter(r => r.status === 'credited'), sum = ok.reduce((s, r) => s + r.amountSatang, 0);
      const waiting = rows.filter(r => r.status === 'review' || r.status === 'processing').length;
      const c = $('[data-today-count]', el), d = $('[data-today-detail]', el);
      if (c) c.textContent = `฿${baht(sum)}`;
      if (d) d.textContent = `เติมสำเร็จ ${ok.length} รายการ${waiting ? ` · รอตรวจ ${waiting}` : ''}`;
      const n = $('[data-hist-n]', el); if (n) n.textContent = waiting ? String(waiting) : '';
      const box = $('[data-stats]', el);
      if (box) box.innerHTML = [['วันนี้ เติมสำเร็จ', `${ok.length} รายการ`, `฿${baht(sum)}`], ['รอตรวจ / กำลังรับเงิน', `${waiting} รายการ`, waiting ? 'ต้องตรวจ' : 'ไม่มีค้าง'], ['ไม่พบยอดเข้า วันนี้', `${mine.filter(r => r.status === 'rejected').length} รายการ`, 'หมดเวลา / ยกเลิก'], ['ในประวัติที่โหลด', `${rows.length} รายการ`, 'ล่าสุด 100 รายการ']]
        .map(([l, v, s]) => `<div class="tp-stat"><span>${l}</span><b>${v}</b><small>${s}</small></div>`).join('');
    }
    function renderTable() {
      const box = $('[data-history]', el); if (!box) return;
      const pages = Math.max(1, Math.ceil(viewRows.length / PAGE)); histPage = Math.min(histPage, pages);
      const from = (histPage - 1) * PAGE, slice = viewRows.slice(from, from + PAGE);
      box.innerHTML = viewRows.length ? `<div class="table-wrap"><table class="tp-table"><thead><tr><th>เวลา / รายการ</th><th>ผู้เล่น</th><th>ช่องทาง</th><th class="num">ยอด / เครดิต</th><th>สถานะ</th><th></th></tr></thead><tbody>${slice.map((r, i) => `<tr><td>${esc(dt(r.createdAt))}<small><code class="tp-id" data-copy="${esc(r.id)}" title="กดเพื่อคัดลอกเลขรายการเต็ม">${esc(r.id.slice(0, 8))}…</code></small></td><td>${esc(r.nickname)}<small>#${esc(r.ownerId)}</small></td><td>${esc(channelName(r.channel))}</td><td class="num"><b>${baht(r.amountSatang)} บาท</b><small>${fmt(r.credits)} ${currency(r.currency)}</small></td><td><span class="tag ${statusTone[r.status] || ''}">${esc(statuses[r.status])}</span></td><td class="end"><button class="btn sm" data-inspect="${from + i}">${r.canResolve && can('give') ? 'ตรวจยอด / ยืนยัน' : 'รายละเอียด'}</button></td></tr>`).join('')}</tbody></table></div>
        ${pages > 1 ? `<div class="pager"><span>${from + 1}–${from + slice.length} จาก ${viewRows.length}</span><button class="btn sm" data-page="-1" ${histPage <= 1 ? 'disabled' : ''}>ก่อนหน้า</button><button class="btn sm" data-page="1" ${histPage >= pages ? 'disabled' : ''}>ถัดไป</button></div>` : ''}` : G.empty('ยังไม่มีรายการตามตัวกรองนี้', 'history');
      $$('[data-inspect]', box).forEach(button => button.onclick = () => void inspect(viewRows[Number(button.dataset.inspect)]));
      $$('[data-page]', box).forEach(button => button.onclick = () => { histPage += Number(button.dataset.page); renderTable(); });
      $$('[data-copy]', box).forEach(code => code.onclick = async () => { try { await navigator.clipboard.writeText(code.dataset.copy); toast('คัดลอกเลขรายการแล้ว'); } catch { toast(code.dataset.copy); } });
    }
    async function loadHistory() {
      const status = $('[data-status]', el).value, owner = $('[data-owner]', el).value.trim();
      const result = await api(`/api/topup/history?status=${encodeURIComponent(status)}&owner=${encodeURIComponent(owner)}`);
      if (!alive) return;
      viewRows = result.rows; histPage = 1;
      if (!status && !owner) allRows = result.rows;
      renderStats(); renderTable();
    }
    async function inspect(row) {
      const editable = row.canResolve && can('give');
      const holder = document.createElement('div'); holder.className = 'tp-review';
      holder.innerHTML = `<p><b>${esc(row.nickname)}</b> · UID ${esc(row.ownerId)}</p><p>ช่องทาง: <b>${esc(channelName(row.channel))}</b><br>ผู้รับเงิน ณ เวลาทำรายการ: <b>${esc(row.recipient)}</b><br>เรทที่ยืนยัน: ${baht(row.rateSatang)} บาท → ${fmt(row.rateCredits)} ${currency(row.currency)}<br>สถานะ: ${esc(statuses[row.status])}</p>
      <label class="field"><span>เลขรายการเติมเงิน</span><input readonly value="${esc(row.id)}"></label><p class="hint">${esc(row.message)}</p>
      ${editable ? `<label class="field"><span>ผลตรวจสอบ</span><select data-resolution><option value="credit">พบเงินเข้าจริง — เพิ่มเครดิตตามเรทเดิม</option>${row.receipt ? '' : '<option value="reject">ไม่พบเงินเข้า — ปิดรายการโดยไม่เพิ่มเครดิต</option>'}</select></label>
      <label class="field"><span>ยอดเงินที่ตรวจพบจริง (บาท)</span><input type="number" min="0.01" max="100000" step="0.01" data-amount value="${(row.receipt?.amountSatang ?? row.expectedSatang)/100}" ${row.receipt ? 'readonly' : ''}></label>
      <label class="field"><span>เลขอ้างอิงจาก TrueMoney (ห้ามใช้ซ้ำ)</span><input data-reference maxlength="120" value="${esc(row.receipt?.reference || '')}" ${row.receipt ? 'readonly' : ''} placeholder="เลขอ้างอิงรายการจากวอลเล็ต"></label>
      <label class="field"><span>บันทึกผลตรวจสอบ (อย่างน้อย 10 ตัวอักษร)</span><textarea data-note rows="3" maxlength="500"></textarea></label><label class="tp-toggle"><input type="checkbox" data-confirm><span>ตรวจยอดเงินเข้าในวอลเล็ตและผู้รับตรงกับรายการนี้แล้ว</span></label>
      <p class="hint">การยืนยันจะเพิ่มเครดิตทันที และบันทึกชื่อ GM ถ้ายังไม่แน่ใจให้ปิดหน้าต่างโดยไม่ยืนยัน</p>` : row.receipt ? `<p>ยอดตามหลักฐาน ${baht(row.receipt.amountSatang)} บาท<br>อ้างอิง: ${esc(row.receipt.reference)}</p>` : ''}`;
      const result = await formModal({ title: editable ? 'ตรวจสอบรายการเติมเงิน' : 'รายละเอียดเติมเงิน', html:holder.outerHTML,
        ok:'ยืนยันผลตรวจสอบ', danger:true, okHidden:!editable,
        onSubmit: async form => {
          const body = { action:$('[data-resolution]',form).value, amountSatang:Math.round(Number($('[data-amount]',form).value)*100),
            reference:$('[data-reference]',form).value.trim(), note:$('[data-note]',form).value.trim(), confirmed:$('[data-confirm]',form).checked };
          if (!body.confirmed || body.note.length < 10 || !body.reference) { toast('ยืนยันผลตรวจยอด ระบุเลขอ้างอิงและเหตุผลอย่างน้อย 10 ตัวอักษร',true); return false; }
          const response = await api(`/api/topup/orders/${encodeURIComponent(row.id)}/resolve`,{method:'POST',body});
          toast(response.message); return true;
        } });
      if (result && alive) await loadHistory();
    }
    const refuse = text => { toast(text, true); const bar = $('[data-savebar]', el); if (bar) bar.classList.remove('hidden'); note(`ยังไม่บันทึก: ${text}`, true); };
    const save = async e => {
      if (!dirty) { toast('การตั้งค่ายังไม่เปลี่ยน'); return; }
      if (cfg.enabled && (cfg.channels.direct || cfg.channels.truewallet) && !/^0[689]\d{8}$/.test(cfg.mobile)) { tab = 'channels'; refuse('ระบุเบอร์ TrueMoney ผู้รับเงินให้ครบ 10 หลัก'); return; }
      if (hasPromptpay && (cfg.promptpayId || cfg.enabled && cfg.channels.promptpay) && !/^(0\d{9}|\d{13}|\d{15})$/.test(cfg.promptpayId)) { refuse('ระบุเลขพร้อมเพย์เป็นตัวเลข 10, 13 หรือ 15 หลัก หรือปิดช่องทางพร้อมเพย์'); return; }
      if (cfg.enabled && cfg.channels.slip && (!cfg.slipAccount || !cfg.slipReceiver)) { refuse('ช่องทางสลิปต้องระบุบัญชีธนาคารและชื่อผู้รับ หรือปิดช่องทางสลิปก่อน'); return; }
      if (hasWindows) for (const id of channelIds) { const s = cfg.schedules[id];
        if (s.enabled && (!timeOk.test(s.from) || !timeOk.test(s.to))) { refuse(`${channelName(id)}: ใส่เวลาปิดและเวลาเปิดอีกครั้งให้ครบ`); return; }
        if (s.enabled && s.from === s.to) { refuse(`${channelName(id)}: เวลาเริ่มปิดกับเวลาเปิดอีกครั้งต้องไม่ตรงกัน`); return; } }
      const result=await act(e.currentTarget,()=>api('/api/topup',{method:'POST',body:{config:hasPromptpay?body(cfg):beforePromptpay(oldServer?legacyBody(body(cfg)):body(cfg)),revision:saved.revision}}));
      if (result && alive) { saved=await api('/api/topup');cfg=withDefaults(structuredClone(saved.config));dirty=false;$('[data-topup-dirty]',acts).textContent='บันทึกแล้ว · ใช้ทันที';draw();toast('บันทึกแล้ว · ใช้ทันที'); }
    };
    $('[data-topup-save]',acts).onclick=save;
    draw();
    // "closed right now" follows the clock, so the tags and lines are refreshed while the page stays open (the timer stops when the page is left).
    G.every(30000, () => { if (alive) refreshReady(); });
  });
})();
