'use strict';
// [RECRIADO] (owner 2026-11-22) Pictures that clan leaders uploaded: clan marks (game-server/src/game/clanPictures.ts, paid with the
// clan mark change card) and clan name cards (game-server/src/game/clanNameCards.ts, free, in every member's inventory). Each row:
// the picture, the clan, its leader, when. Removing one (owner: "เวลาใส่รูปไม่เหมาะสมเราจะลบออกและแคปไปเตือน ทำกับรูปแคลนให้ด้วย"):
// first an evidence picture (the uploaded picture + clan + leader + times + this GM) is saved to this computer and copied for pasting
// in a chat, then the server removes the picture (a mark goes back to the clan's built-in mark, no card back; a name card leaves
// every member's inventory) and, when ticked, mails the clan leader a warning in the game.
(() => {
  const { $, api, esc, icon, card, act, formModal, empty, loading, tbl, dt, toast, state } = window.GM;
  const kb = (n) => (n == null ? '-' : `${Math.max(1, Math.round(n / 1024))} KB`);
  const KINDS = {
    mark: {
      title: 'ตราแคลน', api: 'clan-pictures', remove: 'reset', w: 256, h: 256, game: null, icon: 'flag',
      gone: 'แคลนจะกลับไปใช้ตราเดิมของเกมทันที ไฟล์รูปถูกลบ และไม่คืนบัตรเปลี่ยนตราแคลน (รูปที่ค้างในเครื่องผู้เล่นหายภายใน 5 นาที)',
      warn: 'ตราแคลน (รูปที่อัปโหลด) ของแคลนคุณถูกทีมงานลบแล้ว เพราะรูปไม่เหมาะสม หากอัปโหลดรูปไม่เหมาะสมอีกอาจถูกลงโทษ',
    },
    card: {
      title: 'นามบัตรแคลน', api: 'clan-namecards', remove: 'remove', w: 636, h: 98, game: [318, 49], icon: 'ticket',
      gone: 'นามบัตรนี้หายจากกระเป๋าสมาชิกทุกคนทันที (คนที่ใส่อยู่ถูกถอดออก) ไฟล์รูปถูกลบ หัวแคลนตั้งนามบัตรใหม่ได้หลัง 24 ชั่วโมง (รูปที่ค้างในเครื่องผู้เล่นหายภายใน 5 นาที)',
      warn: 'นามบัตรแคลนของแคลนคุณถูกทีมงานลบแล้ว เพราะรูปไม่เหมาะสม ตั้งนามบัตรใหม่ได้หลัง 24 ชั่วโมง หากอัปโหลดรูปไม่เหมาะสมอีกอาจถูกลงโทษ',
    },
  };
  const src = (k, r) => `api/${k.api}/${encodeURIComponent(r.file)}`;
  // the transparent parts of a picture show as a checkerboard (CSS here, drawn on the evidence)
  const CHECK = 'background:repeating-conic-gradient(#3a414b 0% 25%,#2a2f36 0% 50%) 0 0/16px 16px';
  const pic = (k, r, scale) => `<img src="${src(k, r)}" width="${Math.round(k.w * scale)}" height="${Math.round(k.h * scale)}" alt="" loading="lazy" draggable="false" style="${CHECK};display:block;max-width:100%;height:auto;image-rendering:auto">`;

  const loadImg = (url) => new Promise((ok, no) => {
    const im = new Image();
    im.onload = () => ok(im);
    im.onerror = () => no(new Error('โหลดรูปไม่ได้ (ไฟล์อาจถูกลบไปแล้ว)'));
    im.src = url;
  });
  function checker(g, x, y, w, h) {
    for (let j = 0; j < h; j += 8) for (let i = 0; i < w; i += 8) {
      g.fillStyle = ((i + j) / 8) % 2 ? '#2a2f36' : '#3a414b';
      g.fillRect(x + i, y + j, Math.min(8, w - i), Math.min(8, h - j));
    }
  }
  /** the evidence picture: the uploaded picture at its stored size (+ a name card at its in-game size), then who / when */
  async function evidenceBlob(k, r) {
    const im = await loadImg(src(k, r));
    const font = getComputedStyle(document.body).fontFamily || 'sans-serif';
    const W = 960, pad = 28, gameRow = k.game ? k.game[1] + 28 : 0;
    const lines = [
      ['แคลน', `${r.clanName} (#${r.clanId})`],
      ['หัวแคลน', r.ownerNick || '-'],
      ['อัปโหลดโดย', r.uploaderNick || r.ownerNick || '-'],
      ['อัปโหลดเมื่อ', r.uploadedAt ? dt(r.uploadedAt) : '-'],
      ['บันทึกหลักฐานเมื่อ', dt(new Date().toISOString())],
      ['GM ผู้บันทึก', (state.me && state.me.name) || '-'],
    ];
    const H = pad + 40 + 18 + k.h + 22 + gameRow + lines.length * 32 + pad;
    const cv = document.createElement('canvas');
    cv.width = W; cv.height = H;
    const g = cv.getContext('2d');
    g.fillStyle = '#101317'; g.fillRect(0, 0, W, H);
    g.strokeStyle = '#c9a23f'; g.lineWidth = 3; g.strokeRect(1.5, 1.5, W - 3, H - 3);
    g.textBaseline = 'top';
    g.fillStyle = '#f0c75e'; g.font = `bold 26px ${font}`;
    g.fillText(`หลักฐาน: ${k.title}ไม่เหมาะสม`, pad, pad);
    let y = pad + 40 + 18;
    const x = Math.round((W - k.w) / 2);
    checker(g, x, y, k.w, k.h);
    g.drawImage(im, x, y, k.w, k.h);
    y += k.h + 22;
    if (k.game) {
      const [gw, gh] = k.game, gx = Math.round((W - gw) / 2);
      g.fillStyle = '#9aa4b1'; g.font = `15px ${font}`;
      g.fillText('ขนาดในเกม', pad, y + Math.max(0, (gh - 18) / 2));
      checker(g, gx, y, gw, gh);
      g.drawImage(im, gx, y, gw, gh);
      y += gh + 28;
    }
    g.font = `19px ${font}`;
    for (const [a, b] of lines) {
      g.fillStyle = '#9aa4b1'; g.fillText(a, pad, y);
      g.fillStyle = '#f3f5f7'; g.fillText(b, pad + 200, y);
      y += 32;
    }
    return new Promise((ok, no) => cv.toBlob((b) => (b ? ok(b) : no(new Error('สร้างภาพหลักฐานไม่ได้'))), 'image/png'));
  }
  /** saves the evidence to this computer and copies it (to paste in a chat); the file name, and whether it was copied */
  async function saveEvidence(k, r) {
    const blob = await evidenceBlob(k, r);
    const t = new Date(), p = (n) => String(n).padStart(2, '0');
    const name = `หลักฐาน-${k.title}-แคลน${r.clanId}-${t.getFullYear()}${p(t.getMonth() + 1)}${p(t.getDate())}-${p(t.getHours())}${p(t.getMinutes())}${p(t.getSeconds())}.png`;
    const a = document.createElement('a');
    a.href = URL.createObjectURL(blob);
    a.download = name;
    document.body.appendChild(a);
    a.click();
    a.remove();
    setTimeout(() => URL.revokeObjectURL(a.href), 60_000);
    let copied = false;
    try {
      if (navigator.clipboard && window.ClipboardItem) { await navigator.clipboard.write([new ClipboardItem({ 'image/png': blob })]); copied = true; }
    } catch { /* this browser or address does not allow it: the saved file is enough */ }
    return { name, copied };
  }
  const savedText = (ev) => `บันทึกภาพหลักฐาน ${ev.name} แล้ว${ev.copied ? ' และคัดลอกไว้แล้ว (กด Ctrl+V ในแชทได้เลย)' : ''}`;

  /** the removal dialog: evidence first, then the removal with the optional warning mail */
  async function removeDialog(k, r, after) {
    await formModal({
      title: `ลบ${k.title}ของแคลน ${r.clanName}?`,
      ok: 'แคปหลักฐาน แล้วลบ',
      danger: true,
      html: `<div style="margin:0 0 12px">${pic(k, r, k.game ? 0.75 : 0.5)}</div>
        <p>${esc(k.gone)}</p>
        <p class="hint">ก่อนลบ ระบบบันทึกภาพหลักฐาน (รูป + แคลน + หัวแคลน + เวลา + ชื่อ GM) ลงเครื่องนี้ และคัดลอกไว้ให้วางในแชทได้เลย</p>
        <label class="check"><input type="checkbox" name="warnOn" checked>ส่งจดหมายเตือนหัวแคลน (${esc(r.ownerNick || '-')}) ในเกม</label>
        <label class="field"><span>ข้อความเตือน (ไม่เกิน 200 ตัวอักษร)</span><textarea name="warn" maxlength="200" rows="3">${esc(k.warn)}</textarea></label>`,
      setup: (form) => {
        const on = form.elements.warnOn, text = form.elements.warn;
        on.onchange = () => { text.disabled = !on.checked; };
      },
      onSubmit: async (form) => {
        let ev = null;
        try { ev = await saveEvidence(k, r); } catch (e) { toast(`บันทึกภาพหลักฐานไม่ได้: ${e.message}`, true); }
        const warn = form.elements.warnOn.checked ? form.elements.warn.value.trim() : '';
        const res = await api(`/api/${k.api}/${Number(r.clanId)}/${k.remove}`, { method: 'POST', body: { warn } });
        toast(`${res.message}${ev ? ` · ${savedText(ev)}` : ''}`);
        if (after) await after();
        return true;
      },
    });
  }

  function listPage(kind, hint) {
    const k = KINDS[kind];
    return async ({ el, acts }) => {
      acts.innerHTML = `<button type="button" class="btn" data-reload>${icon('sync')}โหลดใหม่</button>`;
      let rows = [];
      const draw = async () => {
        el.innerHTML = loading;
        ({ rows } = await api(`/api/${k.api}`));
        const head = `<th>รูป</th><th>แคลน</th><th>หัวแคลน</th><th>อัปโหลดเมื่อ</th><th></th>`;
        const body = rows.length ? tbl(head, rows.map((r, i) => `<tr>
            <td style="width:${k.game ? 330 : 72}px">${pic(k, r, k.game ? 0.5 : 0.25)}</td>
            <td><b>${esc(r.clanName)}</b><br><small class="dim">#${r.clanId}${r.members != null ? ` · สมาชิก ${r.members} คน` : ''}</small></td>
            <td>${esc(r.ownerNick || '-')}${r.uploaderNick && r.uploaderNick !== r.ownerNick ? `<br><small class="dim">อัปโหลดโดย ${esc(r.uploaderNick)}</small>` : ''}</td>
            <td style="white-space:nowrap">${esc(r.uploadedAt ? dt(r.uploadedAt) : '-')}<br><small class="dim">${kb(r.bytes)}</small></td>
            <td style="text-align:right;white-space:nowrap">
              <button type="button" class="btn" data-evidence="${i}" title="บันทึกภาพหลักฐานลงเครื่องนี้ และคัดลอกไว้วางในแชท โดยยังไม่ลบ">${icon('history')}แคปหลักฐาน</button>
              <button type="button" class="btn bad" data-remove="${i}">${icon('trash')}ลบ</button></td></tr>`).join(''))
          : empty(`ยังไม่มีแคลนไหนใช้${k.title}ที่อัปโหลด`, k.icon);
        el.innerHTML = card({ title: `${k.title}ที่อัปโหลด (${rows.length})`, ico: k.icon, flush: !!rows.length, body }) + `<p class="hint mt">${hint}</p>`;
      };
      el.onclick = async (e) => {
        const ev = e.target.closest('[data-evidence]'), rm = e.target.closest('[data-remove]');
        if (ev) {
          const r = rows[Number(ev.dataset.evidence)];
          if (r) await act(ev, async () => ({ message: savedText(await saveEvidence(k, r)) }));
        } else if (rm) {
          const r = rows[Number(rm.dataset.remove)];
          if (r) await removeDialog(k, r, draw);
        }
      };
      $('[data-reload]', acts).onclick = () => void draw().catch((err) => { el.innerHTML = empty(err.message, 'alert'); });
      await draw();
    };
  }

  window.GM.page('care/clan-pictures', listPage('mark',
    'หัวแคลนอัปโหลดรูป PNG เป็นตราแคลนได้เอง โดยใช้บัตรเปลี่ยนตราแคลน 1 ใบต่อครั้ง · “แคปหลักฐาน” บันทึกภาพ (รูป + แคลน + หัวแคลน + เวลา) ลงเครื่องและคัดลอกไว้วางในแชท · “ลบ” แคปหลักฐานให้ก่อนแล้วจึงลบ แคลนกลับไปใช้ตราเดิมของเกมทันที ไม่คืนบัตร และส่งจดหมายเตือนหัวแคลนได้'));
  window.GM.page('care/clan-namecards', listPage('card',
    'หัวแคลนอัปโหลดนามบัตรแคลนได้แคลนละ 1 แบบ (PNG 636×98 พอดี) เปลี่ยนได้ไม่จำกัด ไม่ใช้บัตร · สมาชิกทุกคนได้นามบัตรนี้ในกระเป๋าอัตโนมัติ ออกจากแคลนหรือถูกเตะแล้วหายเอง · “ลบ” แคปหลักฐานให้ก่อน แล้วนามบัตรหายจากกระเป๋าสมาชิกทุกคน ส่งจดหมายเตือนหัวแคลนได้ และหัวแคลนตั้งนามบัตรใหม่ไม่ได้ 24 ชั่วโมง'));
})();
