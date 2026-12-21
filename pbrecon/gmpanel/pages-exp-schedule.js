'use strict';
// [RECRIADO] Weekly EXP / Gold multipliers (game-server/src/shared/expBoost.ts). Saving reaches the game at once, no "ส่งเข้าเกม".
(() => {
  const G = window.GM;
  const { $, $$, api, esc, icon, card, empty, switchBox, tag, toast, act, modal, formModal } = G;
  // Monday first; bit = Date.getDay()
  const DAYS = [['จ', 'จันทร์', 2], ['อ', 'อังคาร', 4], ['พ', 'พุธ', 8], ['พฤ', 'พฤหัสบดี', 16], ['ศ', 'ศุกร์', 32], ['ส', 'เสาร์', 64], ['อา', 'อาทิตย์', 1]];
  const WORK = 62, WEEKEND = 65, ALL = 127;
  const clock = m => `${String(Math.trunc(m / 60)).padStart(2, '0')}:${String(m % 60).padStart(2, '0')}`;
  const times = x100 => `x${Number((x100 / 100).toFixed(2))}`;
  const allDay = r => r.startMin === 0 && r.endMin === 1440;
  const dayText = days => days === ALL ? 'ทุกวัน' : days === WORK ? 'จันทร์-ศุกร์' : days === WEEKEND ? 'เสาร์-อาทิตย์' : DAYS.filter(d => days & d[2]).map(d => d[1]).join(' ');
  const timeText = r => allDay(r) ? 'ทั้งวัน' : `${clock(r.startMin)}-${clock(r.endMin)}${r.endMin <= r.startMin ? ' (ข้ามเที่ยงคืน)' : ''}`;
  const payText = r => [r.expX100 > 100 ? `EXP ${times(r.expX100)}` : '', r.goldX100 > 100 ? `Gold ${times(r.goldX100)}` : ''].filter(Boolean).join(' · ') || 'ไม่คูณจริง';
  const leftText = s => s === null ? 'ไม่มีกำหนดจบ' : `เหลือ ${Math.trunc(s / 3600)} ชม. ${Math.trunc(s / 60) % 60} นาที`;
  const body = (r, patch) => ({ id: r.id, name: r.name, enabled: r.enabled, days: r.days, allDay: allDay(r), start: clock(r.startMin), end: clock(r.endMin % 1440), exp: r.expX100 / 100, gold: r.goldX100 / 100, label: r.label, ...patch });

  function edit(r) {
    const d = r || { id: 0, name: '', enabled: true, days: WORK, startMin: 20 * 60, endMin: 22 * 60, expX100: 200, goldX100: 100, label: '' };
    let days = d.days;
    const html = `<div class="form"><label class="field full"><span>ชื่อรายการ <small>(ไว้ดูในหลังบ้าน)</small></span><input name="name" maxlength="40" value="${esc(d.name)}" placeholder="เช่น x2 หลังเลิกงาน" required></label>
      <label class="field"><span>EXP คูณ <small>(x1 ถึง x11)</small></span><input type="number" name="exp" min="1" max="11" step="0.1" value="${d.expX100 / 100}" required></label>
      <label class="field"><span>Gold คูณ <small>(x1 = ไม่คูณ)</small></span><input type="number" name="gold" min="1" max="11" step="0.1" value="${d.goldX100 / 100}" required></label>
      <label class="field full"><span>ข้อความบนป้าย EXP UP <small>(เว้นว่าง = แสดงตัวคูณจริง)</small></span><input name="label" maxlength="20" value="${esc(d.label)}" placeholder="เช่น x5"></label>
      <p class="hint full">ข้อความนี้แทนคำว่า x2 บนป้ายในล็อบบี้ ส่วนเวลาที่เหลือยังนับตามตารางนี้ ผู้เล่นได้จริงตามช่อง EXP / Gold เท่านั้น · ตั้ง EXP และ Gold เป็น x1 ได้ถ้าจะแสดงป้ายอย่างเดียว</p>
      <div class="field full"><span>วัน</span><div class="xs-days">${DAYS.map(x => `<button type="button" class="xs-day" data-day="${x[2]}" title="${x[1]}">${x[0]}</button>`).join('')}
        <span class="xs-quick"><button type="button" class="btn sm plain" data-days="${WORK}">จ-ศ</button><button type="button" class="btn sm plain" data-days="${WEEKEND}">ส-อา</button><button type="button" class="btn sm plain" data-days="${ALL}">ทุกวัน</button></span></div></div>
      <label class="xs-all full"><input type="checkbox" name="allDay" ${allDay(d) ? 'checked' : ''}><span>ทั้งวัน</span></label>
      <label class="field"><span>เริ่ม</span><input type="time" name="start" value="${allDay(d) ? '20:00' : clock(d.startMin)}"></label>
      <label class="field"><span>จบ <small>(น้อยกว่าเวลาเริ่ม = ข้ามเที่ยงคืน)</small></span><input type="time" name="end" value="${allDay(d) ? '22:00' : clock(d.endMin % 1440)}"></label>
      <p class="hint full" data-sum></p></div>`;
    const read = form => ({ id: d.id, name: form.elements.name.value, enabled: d.enabled, days, allDay: form.elements.allDay.checked, start: form.elements.start.value, end: form.elements.end.value,
      exp: Number(form.elements.exp.value), gold: Number(form.elements.gold.value), label: form.elements.label.value });
    return formModal({
      title: r ? 'แก้ไขตารางคูณ' : 'เพิ่มตารางคูณ', html,
      setup: form => {
        const paint = () => {
          $$('[data-day]', form).forEach(b => b.classList.toggle('on', !!(days & Number(b.dataset.day))));
          const all = form.elements.allDay.checked;
          form.elements.start.disabled = all; form.elements.end.disabled = all;
          const v = read(form), pay = [v.exp > 1 ? `EXP x${v.exp}` : '', v.gold > 1 ? `Gold x${v.gold}` : ''].filter(Boolean).join(' · ');
          $('[data-sum]', form).textContent = `${days ? dayText(days) : 'ยังไม่เลือกวัน'} · ${all ? 'ทั้งวัน' : `${v.start}-${v.end}`} · ${pay || 'ยังไม่ได้คูณ'}${v.label.trim() ? ` · ป้ายแสดง “${v.label.trim()}”` : ''}`;
        };
        form.addEventListener('click', e => {
          const one = e.target.closest('[data-day]'), set = e.target.closest('[data-days]');
          if (one) days ^= Number(one.dataset.day);
          if (set) days = Number(set.dataset.days);
          if (one || set) paint();
        });
        form.addEventListener('input', paint);
        paint();
      },
      onSubmit: async form => { toast((await api('/api/exp-schedule', { method: 'POST', body: read(form) })).message); }
    });
  }

  G.page('shop/exp-schedule', async ({ el, acts }) => {
    acts.innerHTML = `<button type="button" class="btn lg" id="xsNew">${icon('plus')}เพิ่มรายการ</button>`;
    let data = await api('/api/exp-schedule');
    const shown = () => data.now.label ? ` <span class="muted">ป้ายแสดง “${esc(data.now.label)}”</span>` : '';
    const now = () => data.now.exp || data.now.gold
      ? `${tag('กำลังคูณ', 'green')} ${data.now.exp ? `EXP <b>x${(data.now.exp + 100) / 100}</b>` : ''} ${data.now.gold ? `Gold <b>x${(data.now.gold + 100) / 100}</b>` : ''} <span class="muted">${data.now.exp || data.now.label ? leftText(data.now.left) : ''}</span>${shown()}`
      : data.now.label ? `${tag('ไม่ได้คูณ')}${shown()} <span class="muted">${leftText(data.now.left)}</span>`
      : `${tag('ไม่ได้คูณ')} <span class="muted">ตอนนี้ไม่มีรายการที่ทำงานอยู่</span>`;
    const draw = () => {
      el.innerHTML = `<div class="xs-now">${now()}</div>
        <p class="hint" style="margin-bottom:16px">บันทึกแล้วมีผลทันที · ซ้อนกันใช้ตัวคูณสูงสุด ไม่บวกกัน · ดูเวลาตอนแมตช์จบ · EXP รวมโบนัสแล้วไม่เกิน “EXP สูงสุดต่อแมตช์”</p>
        ${data.rows.length ? `<div class="grid fill">${data.rows.map(r => card({
          title: r.name, desc: `${dayText(r.days)} · ${timeText(r)}`, ico: 'calendar', tone: r.enabled ? 't-green' : 't-gray', acts: switchBox(r.enabled, `data-xson="${r.id}" aria-label="เปิดใช้งาน"`),
          body: `<div class="stack s"><div><b>${esc(payText(r))}</b>${r.label ? ` <span class="muted">· ป้ายแสดง “${esc(r.label)}”</span>` : ''}</div><div class="row"><button type="button" class="btn sm" data-xsedit="${r.id}">${icon('pencil')}แก้ไข</button><button type="button" class="btn sm bad" data-xsdel="${r.id}">${icon('trash')}ลบ</button></div></div>` })).join('')}</div>`
        : card({ body: empty('ยังไม่มีตาราง — กด “เพิ่มรายการ” ด้านบน', 'calendar') })}`;
    };
    const reload = async () => { data = await api('/api/exp-schedule'); draw(); };
    const row = id => data.rows.find(r => r.id === Number(id));
    $('#xsNew').onclick = async () => { if (await edit(null)) await reload(); };
    el.onclick = async e => {
      const ed = e.target.closest('[data-xsedit]');
      if (ed) { if (await edit(row(ed.dataset.xsedit))) await reload(); return; }
      const del = e.target.closest('[data-xsdel]');
      if (del && await modal({ title: `ลบ “${row(del.dataset.xsdel).name}”?`, ok: 'ลบ', danger: true })) await act(del, () => api(`/api/exp-schedule/${del.dataset.xsdel}`, { method: 'DELETE' }), reload);
    };
    el.onchange = async e => {
      const on = e.target.closest('[data-xson]');
      if (on) await act(on, () => api('/api/exp-schedule', { method: 'POST', body: body(row(on.dataset.xson), { enabled: on.checked }) }), reload);
    };
    G.every(30000, reload);
    draw();
  });
})();
