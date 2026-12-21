'use strict';
// [RECRIADO] (owner 2026-11-26) Pictures of the events: per event a "tile" (the card in the Events menu) and a "banner" (the strip under
// the header of the event's own window). Pick an image, see it as the game draws it, save = shown at once.
// The panel re-encodes every picture to a PNG in the browser (tile banner: cropped to 720 x 240; tile icon: fitted into 256 x 256;
// window banner: cropped to 1024 x 128 at the height you choose), the server checks it again.
(() => {
  const G = window.GM;
  const { $, $$, api, esc, toast, act, can } = G;
  const COVER = { w: 720, h: 240 }, ICON = 256, BANNER = { w: 1024, h: 128 }, LIMIT = 900 * 1024;
  const SAMPLE = { 'daily-login': ['DAILY LOGIN', 'วันสะสม 3 / 7'], 'cumulative-topup': ['TOP-UP REWARDS', 'ยอดสะสม ฿2,650 · ถัดไป ฿3,000'] };
  const TYPES = ['image/png', 'image/jpeg', 'image/webp', 'image/gif'];

  /** draws `bitmap` into a canvas by `paint(ctx, scaleFactor)`; shrinks until the PNG is small enough */
  function png(size, paint) {
    let url = '';
    for (const k of [1, .75, .5]) {
      const canvas = document.createElement('canvas'), { w, h } = size(k);
      canvas.width = w; canvas.height = h;
      const ctx = canvas.getContext('2d'); ctx.imageSmoothingQuality = 'high'; paint(ctx, w, h);
      url = canvas.toDataURL('image/png');
      if (url.length * .75 < LIMIT) break;
    }
    return url;
  }
  async function encodeTile(file, fit) {
    const bitmap = await createImageBitmap(file);
    try {
      if (fit === 'cover') return png(k => ({ w: Math.round(COVER.w * k), h: Math.round(COVER.h * k) }), (ctx, w, h) => {
        const s = Math.max(w / bitmap.width, h / bitmap.height);
        ctx.drawImage(bitmap, (w - bitmap.width * s) / 2, (h - bitmap.height * s) / 2, bitmap.width * s, bitmap.height * s);
      });
      return png(k => { const s = Math.min(ICON / bitmap.width, ICON / bitmap.height, 1) * k; return { w: Math.max(16, Math.round(bitmap.width * s)), h: Math.max(16, Math.round(bitmap.height * s)) }; },
        (ctx, w, h) => ctx.drawImage(bitmap, 0, 0, w, h));
    } finally { bitmap.close(); }
  }
  /** focus 0..100 = which part of a tall picture the strip shows (0 = its top, 100 = its bottom) */
  async function encodeBanner(file, focus) {
    const bitmap = await createImageBitmap(file);
    try {
      return png(k => ({ w: Math.round(BANNER.w * k), h: Math.round(BANNER.h * k) }), (ctx, w, h) => {
        const s = Math.max(w / bitmap.width, h / bitmap.height), dw = bitmap.width * s, dh = bitmap.height * s;
        ctx.drawImage(bitmap, (w - dw) / 2, (h - dh) * focus / 100, dw, dh);
      });
    } finally { bitmap.close(); }
  }
  // the tile exactly as the game draws it (web-client/src/ui/activitiesMenu.css .pb-act)
  function tile(key, label, pic) {
    const [tag, status] = SAMPLE[key] || [key.toUpperCase(), ''];
    const cover = pic?.fit === 'cover';
    const art = !pic ? '<span class="ap-coin">P</span><span class="ap-coin c">C</span>' : pic.fit === 'icon' ? `<img class="ap-icon" src="${esc(pic.url)}" alt="">` : '';
    return `<div class="ap-tile ${cover ? 'cover' : ''}" ${cover ? `style="--pic:url('${esc(pic.url)}')"` : ''}><span class="ap-art">${art}</span><span class="ap-copy"><small>${esc(tag)}</small><b>${esc(label)}</b><em>${esc(status)}</em></span></div>`;
  }

  G.page('shop/activity-pictures', async ({ el, acts }) => {
    acts.innerHTML = '';
    // The panel files go live as soon as they are saved, the server code only at its next restart: until then say so instead of failing.
    let data;
    try { data = await api('/api/activity-pictures'); }
    catch (e) { el.innerHTML = `<div class="card dl-heading"><div><span class="tag">EVENT PICTURES</span><h2>ยังใช้งานไม่ได้</h2><p>ระบบรูปกิจกรรมฝั่งเซิร์ฟเวอร์จะเริ่มทำงานหลังรีสตาร์ตเซิร์ฟเวอร์ครั้งถัดไป — หลังจากนั้นเข้าหน้านี้ใหม่เพื่อตั้งรูป<br><small>(${esc(e.message || 'ไม่พบคำสั่งนี้')})</small></p></div></div>`; return; }
    const pending = {};  // "key:slot" -> { file, fit, focus, url (data URL) }
    const choice = {};   // key -> the tile format picked in the select before a file is chosen (a redraw must not reset it)
    const focusOf = {};  // key -> banner height slider value
    let token = 0;
    const slotCard = t => ({ key: t.closest('[data-ap]').dataset.ap, slot: t.closest('[data-slot]').dataset.slot });

    function tileSection(a, saved, p) {
      const shown = p ? { url: p.url, fit: p.fit } : saved, fit = p?.fit || choice[a.key] || saved?.fit || 'cover';
      return `<div class="ap-slot" data-slot="tile"><div class="row"><h4 class="grow">รูปช่องในเมนูกิจกรรม</h4><span class="hint">${p ? 'ยังไม่ได้บันทึก — ดูตัวอย่างเท่านั้น' : saved ? 'ใช้รูปที่ตั้งไว้' : 'ใช้ไอคอนเดิม'}</span></div>
        <div class="ap-grid"><div>${tile(a.key, a.label, shown)}<p class="hint">ตัวอย่างช่องในเกม (ข้อความในช่องเป็นตัวอย่าง)</p></div>
        <div class="ap-controls"><label class="field"><span>รูปแบบการแสดงรูป</span><select data-ap-fit>
          <option value="cover" ${fit === 'cover' ? 'selected' : ''}>เต็มช่อง — รูปแบนเนอร์ (ตัดตรงกลางเป็น 3 : 1 ให้อัตโนมัติ)</option>
          <option value="icon" ${fit === 'icon' ? 'selected' : ''}>ไอคอนด้านซ้าย — รูปโปร่งใส (แทนเหรียญเดิม ย่อให้พอดี)</option></select></label>
          <label class="field"><span>เลือกรูป (PNG / JPG / WebP / GIF ไม่เกิน 10 MB)</span><input type="file" data-ap-file accept="${TYPES.join(',')}" ${can('shop') ? '' : 'disabled'}></label>
          <p class="hint">แบบเต็มช่อง: ข้อความของกิจกรรมอยู่ทางซ้ายบนแถบมืด ควรให้ส่วนสำคัญของรูปอยู่ทางขวา · ขนาดที่ดีที่สุด 720 × 240 พิกเซล</p>
          <div class="row"><button type="button" class="btn go" data-ap-save ${p ? '' : 'disabled'}>บันทึกรูปนี้</button><button type="button" class="btn" data-ap-cancel ${p ? '' : 'disabled'}>ยกเลิกรูปที่เลือก</button><span class="grow"></span><button type="button" class="btn" data-ap-remove ${saved ? '' : 'disabled'}>ลบรูป (ใช้ไอคอนเดิม)</button></div></div></div></div>`;
    }
    function bannerSection(a, saved, p) {
      const url = p?.url || saved?.url, focus = p ? p.focus : focusOf[a.key] ?? 50;
      return `<div class="ap-slot" data-slot="banner"><div class="row"><h4 class="grow">แบนเนอร์บนหน้าต่าง${esc(a.label)}</h4><span class="hint">${p ? 'ยังไม่ได้บันทึก — ดูตัวอย่างเท่านั้น' : saved ? 'ใช้รูปที่ตั้งไว้' : 'ยังไม่มีแบนเนอร์'}</span></div>
        <div class="ap-grid"><div><div class="ap-banner ${url ? '' : 'empty'}">${url ? `<img src="${esc(url)}" alt="">` : '<span>ยังไม่มีแบนเนอร์</span>'}</div><p class="hint">แถบใต้หัวข้อของหน้าต่างกิจกรรม (ตัวอย่างขนาดย่อ 8 : 1)</p></div>
        <div class="ap-controls"><label class="field"><span>เลือกรูป (PNG / JPG / WebP / GIF ไม่เกิน 10 MB)</span><input type="file" data-ap-file accept="${TYPES.join(',')}" ${can('shop') ? '' : 'disabled'}></label>
          <label class="field"><span>ส่วนของรูปที่จะแสดง (บน ↔ ล่าง)</span><input type="range" min="0" max="100" step="1" value="${focus}" data-ap-focus ${p ? '' : 'disabled'}></label>
          <p class="hint">เลือกรูปอะไรก็ได้ แผงจะตัดเป็นแถบ 8 : 1 ให้ — เลื่อนแถบเพื่อเลือกว่าจะเอาส่วนบนหรือส่วนล่างของรูป · จอมือถือแนวนอนจะซ่อนแบนเนอร์ไว้เพื่อประหยัดที่ · ขนาดที่ดีที่สุด 1024 × 128 พิกเซล</p>
          <div class="row"><button type="button" class="btn go" data-ap-save ${p ? '' : 'disabled'}>บันทึกแบนเนอร์นี้</button><button type="button" class="btn" data-ap-cancel ${p ? '' : 'disabled'}>ยกเลิกรูปที่เลือก</button><span class="grow"></span><button type="button" class="btn" data-ap-remove ${saved ? '' : 'disabled'}>ลบแบนเนอร์</button></div></div></div></div>`;
    }
    function draw() {
      el.innerHTML = `<div class="dl-heading card"><div><span class="tag">EVENT PICTURES</span><h2>รูปกิจกรรม · หน้ากิจกรรมในเกม</h2><p>แต่ละกิจกรรมมีรูป 2 ที่: <b>รูปช่อง</b>ในเมนู “กิจกรรม” และ <b>แบนเนอร์</b>บนหน้าต่างของกิจกรรมนั้น · ผู้เล่นเห็นทันทีที่บันทึก · ไม่ใส่รูป = ช่องใช้ไอคอนเดิม และไม่มีแบนเนอร์ · เลือกรูปอะไรก็ได้ แผงนี้ย่อและตัดให้พอดีเอง</p></div><b>${data.activities.length}<small> กิจกรรม</small></b></div>
        ${data.activities.map(a => {
          const set = data.pictures[a.key] || {};
          return `<section class="card ap-card" data-ap="${esc(a.key)}"><h3>${esc(a.label)}</h3>${tileSection(a, set.tile, pending[a.key + ':tile'])}${bannerSection(a, set.banner, pending[a.key + ':banner'])}</section>`;
        }).join('')}`;
    }
    el.onchange = async e => {
      const t = e.target; if (!t.closest?.('[data-slot]')) return;
      const { key, slot } = slotCard(t), id = key + ':' + slot;
      try {
        if (t.matches('[data-ap-file]') && t.files[0]) {
          const file = t.files[0];
          if (file.size > 10 * 1024 * 1024 || !TYPES.includes(file.type)) throw Error('รองรับ PNG / JPG / WebP / GIF ขนาดไม่เกิน 10 MB');
          if (slot === 'banner') { const focus = focusOf[key] ?? 50; pending[id] = { file, focus, fit: 'cover', url: await encodeBanner(file, focus) }; }
          else { const fit = $('[data-ap-fit]', t.closest('[data-slot]')).value; pending[id] = { file, fit, url: await encodeTile(file, fit) }; }
          draw();
        } else if (t.matches('[data-ap-fit]')) {
          choice[key] = t.value;
          if (pending[id]) { pending[id].fit = t.value; pending[id].url = await encodeTile(pending[id].file, t.value); }
          else if (data.pictures[key]?.tile && data.pictures[key].tile.fit !== t.value) toast('เลือกไฟล์รูปอีกครั้งเพื่อเปลี่ยนรูปแบบการแสดงรูป', true);
          draw();
        }
      } catch (err) { toast(err.message || 'ใช้รูปนี้ไม่ได้', true); }
    };
    // the slider re-crops the banner while it moves; only the preview image is touched so the drag is not interrupted
    el.oninput = async e => {
      const t = e.target; if (!t.matches?.('[data-ap-focus]')) return;
      const { key, slot } = slotCard(t), p = pending[key + ':' + slot]; if (!p) return;
      const mine = ++token; focusOf[key] = p.focus = Number(t.value);
      try { const url = await encodeBanner(p.file, p.focus); if (mine !== token) return; p.url = url; const img = $('.ap-banner img', t.closest('[data-slot]')); if (img) img.src = url; }
      catch (err) { toast(err.message || 'ใช้รูปนี้ไม่ได้', true); }
    };
    el.onclick = async e => {
      const t = e.target.closest('button'); if (!t || !t.closest('[data-slot]')) return;
      const { key, slot } = slotCard(t), id = key + ':' + slot;
      if (t.matches('[data-ap-cancel]')) { delete pending[id]; draw(); }
      else if (t.matches('[data-ap-save]') && pending[id]) await act(t, async () => {
        const up = await api('/api/activity-pictures/upload', { method: 'POST', body: { data: pending[id].url } });
        toast((await api('/api/activity-pictures/save', { method: 'POST', body: { activity: key, slot, file: up.file, fit: pending[id].fit } })).message);
        delete pending[id]; data = await api('/api/activity-pictures'); draw();
      });
      else if (t.matches('[data-ap-remove]')) {
        if (!await G.modal({ title: slot === 'banner' ? 'ลบแบนเนอร์นี้?' : 'ลบรูปช่องนี้?', body: slot === 'banner' ? 'หน้าต่างของกิจกรรมจะไม่มีแบนเนอร์ทันที' : 'ช่องในเมนูจะกลับไปใช้ไอคอนเดิมทันที', ok: 'ลบรูป', danger: true })) return;
        await act(t, async () => { toast((await api('/api/activity-pictures/save', { method: 'POST', body: { activity: key, slot, file: null } })).message); delete pending[id]; data = await api('/api/activity-pictures'); draw(); });
      }
    };
    draw();
  });
})();
