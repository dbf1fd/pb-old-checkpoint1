'use strict';
// Pages of "ดูแลเกม": live rooms, announcements, bans, player reports, bug reports.
(() => {
  const G = window.GM;
  const { A, $, $$, state, api, esc, fmt, dt, toast, act, modal, every, busyTyping, icon, card, empty, loading, tag, tbl, seg, rankIcon, playerPicker,
    playerName, who, logTable, REPORT_TYPES, goPlayer, can, setQuery } = G;

  // ------------------------------------------------------------------ rooms

  const ROOM_STATES = { READY: 'รอเริ่ม', COUNTDOWN: 'นับถอยหลัง', LOADING: 'กำลังโหลด', RENDEZVOUS: 'กำลังเชื่อมต่อ', PRE_BATTLE: 'เตรียมแข่ง', BATTLE_READY: 'เตรียมแข่ง', BATTLE: 'กำลังแข่ง', BATTLE_END: 'จบแมตช์' };

  G.page('care/rooms', async ({ el }) => {
    const load = async () => {
      const data = await api('/api/rooms');
      if (!el.isConnected) return;
      el.innerHTML = `<p class="hint" style="margin-bottom:16px">${fmt(data.roomCount)} ห้อง · อยู่ล็อบบี้ ${fmt(data.lobbyPlayers)} คน · กดชื่อผู้เล่นเพื่อจัดการ</p>
        ${data.rooms.length ? `<div class="grid fill">${data.rooms.map(room => {
          const battle = room.battle, pic = A.map(room.mapId), label = `#${room.roomId + 1} ${esc(room.name)}`;
          return `<section class="card"><div class="room-h">${pic ? `<span class="map-pic">${pic}</span>` : ''}<div class="grow"><b>${label}</b>
              <small>${esc(room.mapName || 'แมพ ' + room.mapId)} · ${esc(A.modeName(room.mode))} · เซิร์ฟ ${room.serverId}${room.locked ? ' · มีรหัส' : ''}${room.botMode ? ' · บอท' : ''}</small>
              <small>หัวห้อง ${esc(room.leader || '-')} · ${room.players}/${room.maxSlots} คน${battle && room.elapsed ? ` · เล่นมา ${Math.floor(room.elapsed / 60)} นาที` : ''}</small></div>
              <div class="r">${tag(esc(ROOM_STATES[room.state] || room.state), battle ? 'green' : '')}${battle ? `<div class="score"><span class="fr">${room.scoreFR}</span> : <span class="ct">${room.scoreCT}</span></div>` : ''}</div></div>
            ${room.slots.length ? tbl('', room.slots.map(s => `<tr class="go-row" data-player="${s.playerId}"><td class="${s.team === 'FR' ? 'fr' : 'ct'} nw">${s.team === 'FR' ? 'ทีมแดง' : 'ทีมน้ำเงิน'}</td>
                <td><div class="who">${rankIcon(s.rank)}<div><b>${esc(s.nickname || 'ID ' + s.playerId)}${s.isLeader ? ' · หัวห้อง' : ''}</b><small>K/D/A ${s.kills}/${s.deaths}/${s.assists} · ปิง ${s.ping}</small></div></div></td>
                <td class="r">${can('punish') ? `<button type="button" class="btn sm bad" data-kick="${s.playerId}" data-name="${esc(s.nickname || 'ID ' + s.playerId)}">${icon('door')}เตะ</button>` : ''}</td></tr>`).join(''))
              : '<div class="card-b hint">ไม่มีผู้เล่น</div>'}
            ${battle ? `<div class="card-b row"><button type="button" class="btn bad" data-end="${esc(room.key)}" data-label="${label}">จบแมตช์</button>
              <button type="button" class="btn" data-draw="${esc(room.key)}" data-label="${label}">จบแบบเสมอ ไม่ให้แต้ม</button></div>` : ''}</section>`;
        }).join('')}</div>` : card({ body: empty('ยังไม่มีห้องเปิดอยู่', 'battle') })}`;
    };
    el.onclick = async e => {
      const kick = e.target.closest('[data-kick]');
      if (kick) {
        if (await modal({ title: `เตะ ${kick.dataset.name} ออกจากเกม?`, text: 'หลุดออกทันที แต่ไม่ได้แบน', ok: 'เตะออก', danger: true }))
          await act(kick, () => api(`/api/players/${kick.dataset.kick}/kick`, { method: 'POST', body: {} }), load);
        return;
      }
      const end = e.target.closest('[data-end],[data-draw]');
      if (end) {
        const draw = !!end.dataset.draw, key = end.dataset.end || end.dataset.draw;
        if (await modal({ title: `จบแมตช์ห้อง ${end.dataset.label}?`, text: draw ? 'จบเป็นเสมอและไม่ให้แต้มใคร' : 'จบทันที ผู้เล่นเห็นหน้าสรุปผลตามปกติ', ok: 'จบแมตช์', danger: true }))
          await act(end, () => api(`/api/rooms/${encodeURIComponent(key)}/end`, { method: 'POST', body: { draw } }), load);
        return;
      }
      goPlayer(e);
    };
    await load();
    every(4000, () => { if (!busyTyping()) load().catch(() => {}); });
  });

  // ------------------------------------------------------------------ announcements

  G.page('care/announce', async ({ el }) => {
    el.innerHTML = `<div class="ann-manual-grid" id="annManualLayout">
        ${card({ title: 'ส่งประกาศ', desc: 'แสดงด้านบนกลางจอ ทั้งล็อบบี้และระหว่างแข่ง', ico: 'megaphone', tone: 't-orange', cls:'ann-manual-compose', id:'annCompose', acts: '<button type="button" class="btn sm" id="annAutoShortcut">ตั้งประกาศอัตโนมัติ</button>', body: `<div class="ann-compose-fields">
          <label class="field"><span>ส่งถึง</span><select id="annScope"><option value="all">ทุกคนออนไลน์</option><option value="room">เฉพาะห้อง</option><option value="channel">เฉพาะแชนเนล</option></select></label><label class="field hidden" id="annRoomRow"><span>ห้อง</span><select id="annRoom"><option value="">เลือกห้อง</option></select></label><div class="form hidden" id="annChannelRow"><label class="field"><span>เซิร์ฟเวอร์</span><input id="annServer" type="number" min="1" value="1"></label><label class="field"><span>แชนเนล</span><input id="annChannel" type="number" min="1" value="1"></label></div>
          <label class="field ann-compose-message"><span>ข้อความประกาศ</span><textarea id="ann" maxlength="200" placeholder="พิมพ์ข้อความประกาศ…"></textarea></label>
          <div class="row"><span class="muted small" id="annCount">0/200</span><span class="grow"></span><button type="button" class="btn go lg" id="annSend">${icon('megaphone')}ส่งประกาศ</button></div></div>` })}
        <div class="ann-manual-side" id="annManualSide">
        ${card({ title: 'เตะทุกคนออก', desc: 'ใช้ก่อนรีสตาร์ทหรือปิดเซิร์ฟเวอร์ ไม่ได้แบน เข้าใหม่ได้', ico: 'door', tone: 't-red', body: `<div class="stack s">
          <p>ออนไลน์ตอนนี้ <b id="annOnline">${fmt(state.onlineCount)}</b> คน</p>
          <label class="check"><input type="checkbox" id="keepStaff" checked> ไม่เตะทีมงาน (GM / MOD)</label>
          <div><button type="button" class="btn bad solid lg" id="kickAll">${icon('door')}เตะทุกคนออก</button></div></div>` })}
        ${card({ title:'ภาพและข้อความสำเร็จรูป', desc:'ใช้กับประกาศที่ส่งจากหน้านี้', ico:'megaphone', cls:'ann-tools-card', id:'annTools', body:`<div class="stack s">
          <div id="annBadgePicker"></div>
          <div class="field"><span>หรือกดเลือกข้อความสำเร็จรูป</span><div class="chips-pick" id="annPresets">
            <button type="button" class="btn sm">เซิร์ฟเวอร์จะปิดปรับปรุงใน 10 นาที</button>
            <button type="button" class="btn sm">เซิร์ฟเวอร์จะรีสตาร์ทใน 5 นาที</button>
            <button type="button" class="btn sm">กิจกรรมแจกของเริ่มแล้ว เช็กกล่องจดหมาย</button></div></div>
          <p class="hint">ประกาศจากหน้านี้ใช้ภาพที่เลือกแทนยศและชื่อ ส่วน /ann ในเกมยังแสดงผู้ประกาศ</p></div>` })}
        </div>
      </div>
      <div id="autoAnnMount"></div>
      <div class="mt">${card({ title: 'ประกาศล่าสุด', ico: 'history', tone: 't-gray', id: 'annLog', flush: true, body: loading })}</div>`;
    // a GM user gets the parts of its rights: announce = message, kick everyone = punish, the history = logs
    if (!can('message')) { $('#annCompose').remove(); $('#annTools').remove(); }
    if (!can('punish')) $('#kickAll').closest('.card').remove();
    if (!$('#annManualSide').children.length) $('#annManualSide').remove();
    if ($('#annManualLayout').children.length===1) $('#annManualLayout').classList.add('single');
    if (!can('logs')) $('#annLog').closest('.mt').remove();
    const loadLog = async () => {
      if (!$('#annLog')) return;
      const logs = await api('/api/logs');
      const box = $('#annLog .card-b'); if (!box) return;
      box.innerHTML = logTable(logs.filter(l => ['announce','auto-announce','auto-announcement-settings','kick-all'].includes(l.action)).slice(0, 15), { player: false });
    };
    if ($('#ann')) {
      const badgePicker = await G.installAnnouncementBadges($('#annBadgePicker'));
      let announcementRooms=[];
      if(can('rooms') || can('system') || can('give')) { const live=await api('/api/rooms'); announcementRooms=live.rooms; $('#annRoom').innerHTML += live.rooms.map(r=>`<option value="${esc(r.key)}">${esc(r.name)} · ${r.serverId}/${r.channelId+1}</option>`).join(''); }
      await G.installAutoAnnouncements($('#autoAnnMount'), announcementRooms);
      $('#annAutoShortcut').onclick=()=>$('#autoAnnouncements').scrollIntoView({behavior:'smooth',block:'start'});
      // only the scope that is chosen shows its own fields
      $('#annScope').onchange = e => { $('#annRoomRow').classList.toggle('hidden', e.target.value !== 'room'); $('#annChannelRow').classList.toggle('hidden', e.target.value !== 'channel'); };
      $('#ann').oninput = e => { $('#annCount').textContent = `${e.target.value.length}/200`; };
      $('#annPresets').onclick = e => { const b = e.target.closest('button'); if (b) { $('#ann').value = b.textContent; $('#ann').dispatchEvent(new Event('input')); } };
      $('#annSend').onclick = async e => {
        const text = $('#ann').value.trim();
        if (!text) { toast('พิมพ์ข้อความก่อน', true); return; }
        if (await modal({ title: 'ส่งประกาศนี้?', text, ok: 'ส่งประกาศ' }))
          await act(e.target.closest('button'), () => api('/api/announce', { method: 'POST', body: { text, badgeId:badgePicker.selectedId(), scope:$('#annScope').value, room:$('#annRoom').value, serverId:Number($('#annServer').value), channelId:Number($('#annChannel').value)-1 } }), async () => { $('#ann').value = ''; $('#ann').dispatchEvent(new Event('input')); await loadLog(); });
      };
    }
    if ($('#kickAll')) $('#kickAll').onclick = async e => {
      const keepStaff = $('#keepStaff').checked;
      if (await modal({ title: 'เตะทุกคนออกจากเกม?', text: `ออนไลน์ ${fmt(state.onlineCount)} คนจะหลุดทันที${keepStaff ? ' (ยกเว้น GM / MOD)' : ''}`, ok: 'เตะทุกคน', danger: true }))
        await act(e.target.closest('button'), () => api('/api/bulk/kick', { method: 'POST', body: { target: 'online', ids: [], keepStaff } }), loadLog);
    };
    await loadLog();
    every(5000, () => { if ($('#annOnline')) $('#annOnline').textContent = fmt(state.onlineCount); });
  });

  // ------------------------------------------------------------------ bans

  G.page('care/bans', async ({ el, params }) => {
    el.innerHTML = `<div class="grid main">
        ${card({ title: 'ถูกแบนอยู่ตอนนี้', ico: 'ban', tone: 't-red', id: 'banList', flush: true, body: loading })}
        ${card({ title: 'แบนผู้เล่น', desc: 'ออนไลน์อยู่จะถูกเตะออกทันที · ปิดแชตทำในหน้าผู้เล่น หัวข้อ “ลงโทษ”', ico: 'shield', tone: 't-amber', body: `<div class="stack s">
          <div class="field"><span>1. ค้นหาผู้เล่น</span><div id="banPick"></div></div>
          <div class="form"><label class="field"><span>2. นานเท่าไร</span><select id="bDays">${G.BAN_DAYS}</select></label>
            <label class="field"><span>3. เหตุผล</span><input id="bReason" maxlength="200" placeholder="เช่น ใช้โปรแกรมโกง"></label></div>
          <div><button type="button" class="btn bad solid lg" id="bGo">${icon('ban')}แบน</button></div></div>` })}</div>`;
    const picker = playerPicker($('#banPick'), { multiple: false, placeholder: 'พิมพ์ชื่อผู้เล่นที่จะแบน' });
    // [RECRIADO] (owner 2026-12-04 "ติดหน้า 504 ... ค่อยๆโหลดเป็นชุดๆทีละหน้า ให้สลับหน้าซ้ายขวาก่อนหน้าได้ สามารถใส่เลขหน้าได้") one page of
    // 50 at a time from /api/bans?page=N, with previous / next and a page number box. A server from before the paging answers the whole
    // list as an array: it is cut into pages here.
    const SIZE = 50;
    let page = Math.max(0, (Number(params.get('page')) || 1) - 1), pagesN = 1, loadSeq = 0;
    const pagerHtml = (total, at, n) => `<div class="pager ban-pager" style="padding:12px 16px"><span class="muted">${fmt(total)} คน · หน้า ${fmt(at + 1)} จาก ${fmt(n)}</span>
        <button type="button" class="btn sm" data-pg="${at - 1}" ${at <= 0 ? 'disabled' : ''}>‹ ก่อนหน้า</button>
        <label class="small muted" style="display:flex;align-items:center;gap:6px">หน้า <input type="number" id="banPage" min="1" max="${n}" value="${at + 1}" inputmode="numeric"
          style="width:72px;text-align:center" title="พิมพ์เลขหน้าแล้วกด Enter"> / ${fmt(n)}</label>
        <button type="button" class="btn sm" data-pg="${at + 1}" ${at + 1 >= n ? 'disabled' : ''}>ถัดไป ›</button></div>`;
    const load = async () => {
      const seq = ++loadSeq;
      const box = $('#banList .card-b');
      if (box && box.dataset.loaded) box.style.opacity = '.55'; // the old page stays in view while the next one comes
      let data;
      try { data = await api(`/api/bans?page=${page}&size=${SIZE}`); }
      catch (e) { if (seq === loadSeq && $('#banList')) { $('#banList .card-b').style.opacity = ''; $('#banList .card-b').innerHTML = `<div class="err-box">${esc(e.message)}</div>`; } return; }
      if (seq !== loadSeq || !$('#banList')) return; // a newer page was asked meanwhile
      if (Array.isArray(data)) data = { rows: data.slice(page * SIZE, page * SIZE + SIZE), total: data.length, page, size: SIZE };
      pagesN = Math.max(1, Math.ceil(data.total / (data.size || SIZE)));
      if (!data.rows.length && data.total > 0 && page > 0) { page = pagesN - 1; return load(); } // past the end: the last page
      page = data.page ?? page;
      setQuery('care/bans', page > 0 ? 'page=' + (page + 1) : '');
      const body = $('#banList .card-b');
      body.style.opacity = ''; body.dataset.loaded = '1';
      body.innerHTML = data.rows.length ? tbl('<th>ผู้เล่น</th><th>ถึง</th><th>เหตุผล</th><th></th>', data.rows.map(b => `<tr class="go-row" data-player="${b.id}">
          <td>${who(b, `ID ${b.id}${b.by ? ' · โดย ' + esc(b.by) : ''}`)}</td>
          <td class="nw">${b.permanent ? tag('ถาวร', 'red') : b.end ? `<span class="tn small">${esc(dt(b.end))}</span>` : ''}${b.autoBan ? ' ' + tag('อัตโนมัติ', 'red') : ''}</td>
          <td class="small">${esc(b.reason || '-')}</td>
          <td class="r"><button type="button" class="btn sm good" data-unban="${b.id}" data-name="${esc(b.nickname || b.username)}">${icon('check')}ปลดแบน</button></td></tr>`).join('')) + pagerHtml(data.total, page, pagesN)
        : empty('ไม่มีผู้เล่นที่ถูกแบนอยู่', 'check');
    };
    const goPage = n => { n = Math.max(0, Math.min(pagesN - 1, Math.trunc(n))); if (Number.isFinite(n) && n !== page) { page = n; load(); } else if ($('#banPage')) $('#banPage').value = page + 1; };
    el.onkeydown = e => { if (e.target.id === 'banPage' && e.key === 'Enter') { e.preventDefault(); goPage(Number(e.target.value) - 1); } };
    el.onchange = e => { if (e.target.id === 'banPage') goPage(Number(e.target.value) - 1); };
    el.onclick = async e => {
      const pg = e.target.closest('[data-pg]');
      if (pg) { if (!pg.disabled) goPage(Number(pg.dataset.pg)); return; }
      if (e.target.id === 'banPage' || e.target.closest('.ban-pager')) return;
      const b = e.target.closest('[data-unban]');
      if (b) {
        if (await modal({ title: `ปลดแบน ${b.dataset.name}?`, text: 'เข้าเกมได้ตามปกติทันที', ok: 'ปลดแบน' })) await act(b, () => api(`/api/players/${b.dataset.unban}/unban`, { method: 'POST', body: {} }), load);
        return;
      }
      if (e.target.closest('#bGo')) {
        const target = picker.get()[0];
        if (!target) { toast('ขั้นที่ 1: ค้นหาแล้วกดเลือกผู้เล่นก่อน', true); return; }
        const days = Number($('#bDays').value), reason = $('#bReason').value.trim();
        if (await modal({ title: `แบน ${playerName(target)} ${days ? days + ' วัน' : 'ถาวร'}?`, text: 'ถูกเตะออกและเข้าเกมไม่ได้จนหมดเวลาหรือปลดแบน', ok: 'แบน', danger: true }))
          await act($('#bGo'), () => api(`/api/players/${target.id}/ban`, { method: 'POST', body: { days, reason } }), async () => { picker.clear(); $('#bReason').value = ''; await load(); });
        return;
      }
      if ($('#banList').contains(e.target)) goPlayer(e);
    };
    await load();
  });

  // ------------------------------------------------------------------ anti-cheat findings (game-server/src/game/antiCheat.ts)

  // what each kind means, in the GM's words (the detail column keeps the raw English line of the check)
  const CHEAT_KINDS = {
    // [RECRIADO] (2026-11-13) light match PVS / hit gate / behavioural score / signed sentinel reports
    behaviour: 'คะแนนพฤติกรรมเล็งผิดปกติ (ESP/aimbot)', 'behaviour-ban': 'แบนอัตโนมัติ: คะแนนพฤติกรรมสูงติดกันหลายช่วง',
    'aim-gate': 'ทิศกระสุนไม่ตรงกับกล้อง (silent aim)', 'pvs-hit': 'ยิงโดนคนที่ผู้ยิงมองไม่เห็น (ทะลุกำแพง)',
    'telemetry-replay': 'รายงานจากเครื่องถูกส่งซ้ำ/สลับลำดับ', 'telemetry-forged': 'รายงานจากเครื่องลายเซ็นไม่ถูกต้อง',
    'proto-tamper': 'ฟังก์ชันของเกมถูกแก้ระหว่างเล่น (script inject)', 'extra-canvas': 'มี canvas แปลกปลอมบนหน้าเกม (ESP overlay)', 'foreign-code': 'มีโค้ดที่ไม่ใช่ของเกมทำงานในหน้าเกม (ดูจากที่มา ไม่ใช่ชื่อ)',
    'chams-material': 'วัสดุตัวละครศัตรูถูกแก้ให้มองทะลุ (chams)', 'unknown-global': 'มีตัวแปร/สคริปต์แปลกปลอมบนหน้าเกม',
    speed: 'ความเร็วที่หัวห้องวัดได้เกินเกณฑ์', teleport: 'ตำแหน่งเปลี่ยนไกลระหว่างแพ็กเก็ต', 'hp-over': 'เลือดที่รายงานเกินค่าอ้างอิง', godmode: 'ดาเมจกับเลือดที่รายงานไม่สอดคล้อง',
    'aim-origin': 'กระสุนมาจากจุดที่ไม่ได้ยืน (aimbot)', 'aim-target': 'กระสุนโดนจุดที่เป้าไม่ได้อยู่ (aimbot / magic bullet)', 'aim-dir': 'ยิงโดนนอกแนวที่เล็ง (magic bullet)',
    loadout: 'ใช้อาวุธที่ไม่ได้ถือ (weapon hack)', damage: 'ดาเมจ / ระยะเกินค่าอาวุธ (damage hack)', rate: 'ยิงถี่เกินอาวุธ (rapid fire)',
    stats: 'อาวุธที่ระบบไม่รู้จัก', record: 'ส่งข้อมูลแทนช่องคนอื่น', 'spoof-slot': 'ปลอมหมายเลขช่อง (packet spoof)',
    'battle-packets': 'แพ็กเก็ตแมตช์ที่เซิร์ฟเวอร์ปฏิเสธ', 'battle-timing': 'แพ็กเก็ตไม่ตรงกับสถานะแมตช์ (ข้อมูล)', 'aim-suspect': 'สถิติคิล/เฮดช็อตควรตรวจสอบ',
    'weapon-not-owned': 'เกิดพร้อมอาวุธที่ไม่มีในกระเป๋า', 'legacy-record': 'ส่งคำสั่งรุ่นเก่าที่เกมบนเว็บไม่เคยส่ง (ไคลเอนต์ดัดแปลง)', 'bad-pose': 'ส่งตำแหน่งที่ไม่ใช่ตัวเลข (ไคลเอนต์ดัดแปลง)', 'aim-range': 'ยิงโดนไกลเกินระยะปืน (ข้อมูล)', 'godmode-srv': 'โดนยิงแล้วเลือดไม่ลดตามที่เซิร์ฟเวอร์นับ (อมตะ)', 'respawn-alive': 'ขอเกิดใหม่ทั้งที่เซิร์ฟเวอร์ยังไม่เห็นว่าตาย', 'host-kick-flood': 'หัวห้องขอเตะคนอื่นถี่เกิน',
    fly: 'ลอยกลางอากาศ (fly hack)', 'fly-ban': 'แบนอัตโนมัติ: โปรลอย (fly hack)', 'godmode-ban': 'อมตะ: โดนยิงเกิน 6 เท่าของเลือดเต็มแต่เลือดไม่ลด', 'ban-evade': 'บัญชีใหม่จาก IP ของบัญชีที่ถูกแบน (หนีแบน)',
    'fire-view': 'ทิศยิงกับกล้องไม่ตรงกัน (ต้องตรวจเวอร์ชันและหลักฐานเพิ่ม)', 'cam-jump': 'กล้องตอนยิงต่างจากท่าทางที่รายงาน (ข้อมูล)',
    'react-pre': 'เป้าจ่ออยู่ก่อนศัตรูโผล่ (pre-aim)', 'react-fast': 'เป้าเข้าศัตรูที่เพิ่งโผล่เร็วเกินคน', 'aim-fine': 'เล็งตรงหัว/อกเป๊ะระดับ 0.1 องศา (aimbot)',
    'aim-trace': 'ร่องรอยเมาส์ไม่เหมือนมือคน (ข้อมูล)', 'input-synthetic': 'event เมาส์/คีย์บอร์ดที่สคริปต์สร้างเอง (input injection)',
    'speed-steady': 'วิ่งเร็วเกินตัวละครตอนเน็ตนิ่ง (speed hack)', 'burst-steady': 'ยิงรัวเป็นชุดตอนเน็ตนิ่ง (rapid fire)', 'time-fast': 'เวลาในเครื่องเดินเร็วกว่าเซิร์ฟเวอร์ (speed hack)',
    'speed-distance': 'ระยะวิ่งเกินความเร็วจริงจากเวลาเซิร์ฟเวอร์', 'fly-sustained': 'ลอยต่อเนื่องเหนือพื้นจากหลักฐานเซิร์ฟเวอร์',
    'evade-ban': 'แบนอัตโนมัติ: หนีแบน + วิ่งเร็ว (speed hack)', 'kill-forged': 'แจ้งฆ่าคนที่ไม่ได้ตาย (ไม่มีสัญญาณตายจากเครื่องเหยื่อ)', 'bomb-forged': 'แจ้งวาง/กู้ระเบิดที่ไม่ผ่านการตรวจ', 'speed-ban': 'แบนอัตโนมัติ: โปรวิ่งเร็ว (speed hack)',
    'browser-evade': 'แบนอัตโนมัติ: หนีแบน (เบราว์เซอร์เดียวกับบัญชีที่ถูกแบน)', 'hook-ban': 'แบนอัตโนมัติ: สคริปต์ครอบภาพ (wallhack/ESP)', 'tool-ban': 'แบนอัตโนมัติ: พบโปรแกรมช่วยเล่น (ESP/aimbot) ในหน้าเว็บ', 'pvs-wall': 'ยิงโดนคนที่มองไม่เห็นนานเกิน 2 วินาทีซ้ำๆ (ทะลุกำแพง)', 'pvs-wall-ban': 'แบนอัตโนมัติ: ยิงทะลุกำแพงใส่ศัตรูที่มองไม่เห็นซ้ำๆ',
    'aim-ban': 'แบนอัตโนมัติ: โปรเล็ง (aimbot)', 'aim-snap': 'หันเป้าเร็วแล้วฆ่าทันที (aimbot)', 'aim-lock-move': 'ล็อกเป้าศัตรูที่กำลังวิ่ง (aimbot)', 'aim-lock': 'เล็งตรงหัว/อกแม่นผิดคน (aimbot)', 'aim-accuracy': 'ยิงโดนเป้าสูงผิดปกติ (aimbot)', 'aim-headshot': 'เฮดช็อตสูงผิดปกติ (aimbot)', 'wall-track': 'เล็งตามศัตรูหลังกำแพง (wallhack)', 'wall-shot': 'ยิงใส่ศัตรูหลังกำแพง (wallhack)', 'fast-reload': 'รีโหลดเร็วเกินปืน (fast reload)', 'fast-switch': 'สลับปืนเร็วเกิน (quick switch)', 'fire-rate': 'ยิงถี่เกินปืน (rapid fire)', 'speed-move': 'วิ่งเร็ว/วาร์ป (speed hack)', 'fire-origin': 'ยิงจากจุดที่ไม่ได้ยืน / ทะลุกำแพง',
    'ai-kill-rate': 'ห้อง AI: คิลเกินเพดานรางวัล', 'ai-score': 'ห้อง AI: คะแนนทีมเกินเพดาน', 'ai-result': 'ห้อง AI: ผลแมตช์ (ข้อมูล)',
    // [RECRIADO] (2026-11-14) the guard heartbeat watchdog (game/guardWatch.ts) and the automation / CDP traces (antiCheatClient.ts)
    'guard-silent': 'ตัวกันโปรในหน้าเว็บเงียบหายกลางแมตช์ (ถูกปิด / บล็อก)', 'guard-stalled': 'ตัวกันโปรในหน้าเว็บหยุดทำงานแต่ยังส่งสัญญาณ (ถูกหยุด)', 'automation': 'หน้าเว็บถูกคุมด้วยโปรแกรมอัตโนมัติ / CDP (Puppeteer, Playwright, chromedriver)',
    'gl-depth': 'มองทะลุกำแพง: depth test ถูกบังคับผ่าน (wallhack)', 'gl-hook': 'ฟังก์ชันวาดภาพ/เน็ตในเบราว์เซอร์ถูกครอบ (script inject)', 'const-tamper': 'ค่าคงที่ในเครื่องไม่ตรงกับตอนเริ่ม', 'hp-tamper': 'เลือดในเครื่องไม่ตรงค่าอ้างอิง', 'speed-tamper': 'ความเร็วในเครื่องเกินเกณฑ์', 'time-tamper': 'นาฬิกาเบราว์เซอร์คลาดเคลื่อน',
    // [RECRIADO] (2026-11-22) DATA_GUARD (game/dataGuard.ts): weapons.json / the game's scripts edited in the player's browser (DevTools Local Overrides)
    'data-tamper': 'ไฟล์เกมในเครื่องถูกแก้ (weapons.json / สคริปต์เกม ผ่าน DevTools Local Overrides)', 'data-swap': 'weapons.json ในเครื่องไม่ตรงกับเซิร์ฟเวอร์ ระบบโหลดไฟล์จริงมาแทนแล้ว (ข้อมูล)',
    'data-guard-mass': 'หลายบัญชีได้ไฟล์ไม่ตรงพร้อมกัน: ไฟล์ของเซิร์ฟเวอร์เองอาจไม่ตรงกัน (พักการเตะ/แบน 1 ชม.)'
  };
  const CHEAT_SOURCE = { server: 'เซิร์ฟเวอร์', host: 'หัวห้อง', client: 'เครื่องผู้เล่น' };
  const CHEAT_SEVERITY = { kick: ['ร้ายแรง', 'red'], suspect: ['น่าสงสัย', 'amber'], info: ['ข้อมูล', ''] };
  const CHEAT_ACTION = { ban: ['แบนแล้ว', 'red'], kick: ['เตะออกแล้ว', 'red'], 'kick-off': ['ไม่ได้เตะ (ปิดอยู่)', 'amber'], gm: ['ไม่เตะ (บัญชี GM)', 'blue'], none: ['', ''] };
  const kindText = k => CHEAT_KINDS[k] || k;
  // [RECRIADO] (2026-11-13) the behavioural score's parts (lightBehaviour.ts): which features filled the score, out of 100 each
  const BEHAVIOUR_PARTS = { preAim: 'เล็งหัวศัตรูหลังกำแพง', snap: 'สะบัดเป้าแล้วยิงทันที', lockFast: 'ล็อกหัวเร็วกว่าคน', headshot: 'เฮดช็อต', farAccuracy: 'แม่นระยะไกล', killTime: 'เวลาฆ่าสม่ำเสมอผิดปกติ' };
  const behaviourText = ev => {
    if (!ev || ev.score == null) return '';
    const parts = Object.entries(ev.parts || {}).filter(([, v]) => v != null).map(([k, v]) => `${esc(BEHAVIOUR_PARTS[k] || k)} ${Math.round(v * 100)}`).join(' · ');
    const pre = Array.isArray(ev.preAim) && ev.preAim.length ? `<div class="muted">เล็งหลังกำแพง ${fmt(ev.preAim.length)} ครั้งล่าสุด: ${ev.preAim.map(p => `ศัตรูช่อง ${esc(p.enemy)} ${esc(p.ms)} ms`).join(', ')}</div>` : '';
    return `<div class="muted">คะแนน ${esc(ev.score)}/100${ev.consecutive ? ` · สูงติดกัน ${fmt(ev.consecutive)} ช่วง` : ''} · ยิง ${fmt(ev.shots || 0)} นัด โดน ${fmt(ev.hits || 0)}</div>${parts ? `<div class="muted">${parts}</div>` : ''}${pre}`;
  };
  // [RECRIADO] wall-track / wall-shot, then fire-origin / speed-move are hidden (owner 2026-10-30: honest players he watched live had
  // hundreds of them; the position ones follow the player's network). The server stops writing them at its next restart, the rows
  // before were removed. Shown again with wall=1 in the page's hash params.
  const WALL_KINDS = new Set(['wall-track', 'wall-shot', 'fire-origin', 'speed-move']);

  /** the ban dialog of one finding: days + a reason prefilled with the kind (the same /api/players/#/ban as the player page) */
  async function banFromReport(r, after) {
    const reason = `ระบบกันโกง: ${kindText(r.kind)}`;
    const ok = await G.formModal({
      title: `แบน ${r.nickname || 'ID ' + r.playerId}?`, ok: 'แบน', danger: true,
      html: `<div class="stack s"><p class="hint">ถูกเตะออกและเข้าเกมไม่ได้จนหมดเวลาหรือปลดแบน · รายงานโกงของคนนี้จะถูกทำเครื่องหมายว่าตรวจแล้ว</p>
        <div class="form"><label class="field"><span>นานเท่าไร</span><select name="days">${G.BAN_DAYS}</select></label>
        <label class="field"><span>เหตุผล</span><input name="reason" maxlength="200" value="${esc(reason)}"></label></div></div>`,
      onSubmit: async form => {
        const res = await api(`/api/players/${r.playerId}/ban`, { method: 'POST', body: { days: Number(form.elements.days.value), reason: form.elements.reason.value.trim() } });
        await api(`/api/anticheat/player/${r.playerId}/reviewed`, { method: 'POST', body: {} }).catch(() => {});
        toast(res.message);
      }
    });
    if (ok) await after();
  }

  G.page('care/anticheat', async ({ el, params }) => {
    let page = 0, rows = [], sum = null;
    const filter = { severity: params.get('severity') || 'serious', player: params.get('player') || '', kind: params.get('kind') || '', reviewed: params.get('reviewed') || '' };
    const query = () => `page=${page}&severity=${encodeURIComponent(filter.severity)}${filter.player ? `&player=${encodeURIComponent(filter.player)}` : ''}${filter.kind ? `&kind=${encodeURIComponent(filter.kind)}` : ''}${filter.reviewed ? `&reviewed=${filter.reviewed}` : ''}`;
    el.innerHTML = `<p class="hint" style="margin-bottom:16px">แมตช์ใหม่ให้ <b>เซิร์ฟเวอร์คุมเลือด การยิง กระสุน บอต และผลการแข่งขัน</b> เครื่องผู้เล่นส่งคำสั่งและรับผลจริง คำสั่งเก่า ซ้ำ หรือไม่ผ่านการตรวจถูกข้ามหรือปรับสถานะ โดยไม่สะสมโทษกันโปร
      · เตะบัญชีอัตโนมัติเฉพาะการปลอมช่องผู้เล่นซ้ำที่เซิร์ฟเวอร์ยืนยันได้ (ถ้าเปิดสวิตช์) · หัวห้องและเครื่องผู้เล่นไม่มีสิทธิ์สั่งเตะบัญชี · รายงานจากระบบเดิมยังแสดงตามวันที่ ไม่ใช่หลักฐานยืนยันว่าโกง การแบนทีมงานตัดสินใจเอง · เก็บรายงานไว้ 90 วัน</p>
      <div id="acSum">${loading}</div>
      <div class="row" style="margin:12px 0;gap:8px;flex-wrap:wrap">${seg([['serious', 'ร้ายแรง + น่าสงสัย'], ['kick', 'ร้ายแรง'], ['suspect', 'น่าสงสัย'], ['info', 'ข้อมูล'], ['all', 'ทั้งหมด']], filter.severity, 'sev')}
        ${seg([['', 'ทุกรายการ'], ['0', 'ยังไม่ได้ตรวจ'], ['1', 'ตรวจแล้ว']], filter.reviewed, 'revf')}
        <input id="acPlayer" type="search" placeholder="กรองด้วย ID ผู้เล่น" value="${esc(filter.player)}" style="max-width:200px" inputmode="numeric">
        <span class="grow"></span><button type="button" class="btn sm" id="acReload">${icon('refresh')}รีเฟรช</button></div>`
      + card({ flush: true, id: 'acList', body: loading }) + '<div class="pager"><button type="button" class="btn sm" id="acMore">โหลดเพิ่ม</button></div>';
    const notReady = e => /404|ไม่พบ/.test(e.message) ? 'เซิร์ฟเวอร์เกมที่รันอยู่ยังไม่มีระบบกันโกงเวอร์ชันนี้ — รอการรีสตาร์ตเซิร์ฟเวอร์ แล้วหน้านี้จะใช้ได้' : e.message;
    // [RECRIADO] the aim ban (owner 2026-10-29): switch + length; an older running server has no such setting yet
    const AIM_BAN_LEN = [[1, '1 วัน'], [3, '3 วัน'], [7, '7 วัน'], [30, '30 วัน'], [90, '90 วัน'], [0, 'ถาวร']];
    const aimBanCard = () => {
      const head = '<small class="muted">แบนอัตโนมัติ (โปรเล็ง)</small>';
      if (sum.aimBan === undefined) return `<section class="card"><div class="card-b">${head}<div style="margin-top:6px"><b>รอรีสตาร์ตเซิร์ฟเวอร์</b></div><small class="muted">ตั้งค่าได้หลังรีสตาร์ตเซิร์ฟเวอร์</small></div></section>`;
      const d = Number(sum.aimBanDays) || 0, len = d ? `${d} วัน` : 'ถาวร';
      const opts = AIM_BAN_LEN.some(([x]) => x === d) ? AIM_BAN_LEN : [...AIM_BAN_LEN, [d, len]];
      const pick = can('punish') ? `<select id="acAimBanDays" aria-label="ระยะเวลาแบน" style="max-width:110px;margin-left:auto">${opts.map(([x, t]) => `<option value="${x}"${x === d ? ' selected' : ''}>${t}</option>`).join('')}</select>` : `<span style="margin-left:auto">${esc(len)}</span>`;
      return `<section class="card"><div class="card-b">${head}<div class="row" style="margin-top:6px">${can('punish') ? G.switchBox(sum.aimBan, 'id="acAimBan"') : tag(sum.aimBan ? 'เปิด' : 'ปิด', sum.aimBan ? 'green' : 'amber')}<b>${sum.aimBan ? 'เปิด' : 'ปิด'}</b>${pick}</div>`
        + `<small class="muted">ในแมตช์เดียว: ยิงระยะ 8 ม.+ เป้าจับหัว/อกพอดี 40%+ (60 นัดขึ้นไป) และยิงก่อนรีโหลดเสร็จ 5+ นัด · หรือเป้าจับพอดี 50%+ จาก 100 นัดขึ้นไป · หรือลอยเหนือพื้น 1.3 ม.+ ตั้งแต่ 5 ครั้ง สูงสุด 2.5 ม.+ และคนละที่อย่างน้อย 3 จุด · หรือลอยต่อเนื่องเหนือพื้นที่ตรวจยืนยัน 2.5 ม.+ ครบ 5 ช่วง ช่วงละ 2 วินาที ใน 3 จุด · วิ่งเร็วตรวจทั้งช่วงเน็ตนิ่งและระยะจริงตามเวลาเซิร์ฟเวอร์ แบนแยกจากสวิตช์นี้ · ไม่นับนัดสไนเปอร์ในการจับเป้า ไม่ใช้พื้นที่ไม่ทราบหรือวัตถุจุดเดียวเป็นหลักฐานแบนลอย · ไม่แบน GM / บัญชีที่เฝ้าดู</small></div></section>`;
    };
    const summary = async () => {
      try {
        sum = await api('/api/anticheat/summary');
      } catch (e) { if ($('#acSum')) $('#acSum').innerHTML = `<div class="err-box">${esc(notReady(e))}</div>`; return; }
      if (!el.isConnected || !$('#acSum')) return;
      const stat = (h, v, d, href) => `<${href ? `a href="${href}"` : 'section'} class="card"><div class="card-b"><small class="muted">${esc(h)}</small><div style="font-size:26px;font-weight:700;line-height:1.2">${esc(v)}</div><small class="muted">${esc(d)}</small></div></${href ? 'a' : 'section'}>`;
      $('#acSum').innerHTML = `<div class="grid fill" style="margin-bottom:16px">${[
        stat('ตรวจพบ 24 ชม.', fmt(sum.reports), `${fmt(sum.players)} บัญชี · น่าสงสัย ${fmt(sum.suspects)}`),
        stat('เตะออกอัตโนมัติ', fmt(sum.kicks), 'ครั้งใน 24 ชม.'),
        stat('รอตรวจ', fmt(sum.open), 'รายการร้ายแรง / น่าสงสัยที่ยังไม่ได้ทำเครื่องหมาย'),
        `<section class="card"><div class="card-b"><small class="muted">เตะอัตโนมัติ</small><div class="row" style="margin-top:6px">${can('punish') ? G.switchBox(sum.autoKick, 'id="acKick"') : tag(sum.autoKick ? 'เปิด' : 'ปิด', sum.autoKick ? 'green' : 'amber')}<b>${sum.autoKick ? 'เปิด' : 'ปิด'}</b></div><small class="muted">เฉพาะหลักฐานที่เซิร์ฟเวอร์ยืนยัน · หัวห้องไม่มีสิทธิ์สั่งเตะบัญชี · ปิด = บันทึกอย่างเดียว</small></div></section>`,
        aimBanCard()].join('')}</div>`
        // [RECRIADO] (owner 2026-11-20 "ตอนนี้อุดให้หมดเลยที่พบช่องโหว่") a GM lifted a ban the anti-cheat made: every such unban of the last 7 days
        // that the owner did not make himself, first on the page. Rights are not changed. An older running server sends no `autoUnbans`.
        + ((ub => ub.length ? card({ title: `GM ปลดแบนที่ระบบกันโกงแบนไว้ (${fmt(ub.length)} ครั้ง · 7 วัน)`, ico: 'alert', tone: 't-red', flush: true, cls: 'mb', body: tbl('<th>ปลดเมื่อ</th><th>GM ที่ปลด</th><th>ผู้เล่น</th><th>เหตุผลที่ระบบแบน</th><th class="r">ปลดหลังแบน</th><th></th>',
          ub.map(u => `<tr class="go-row" data-player="${u.playerId}"><td class="small tn nw">${esc(dt(u.at))}</td><td><b>${esc(u.actor)}</b></td><td><a class="link" href="#/player/${u.playerId}">${esc(u.nickname || 'ID ' + u.playerId)}</a><div class="small muted">ID ${esc(u.playerId)}${u.bannedNow ? ' · ' + tag('ถูกแบนอยู่', 'red') : ''}</div></td>
            <td class="small">${esc(u.reason)}</td><td class="r nw">${u.minutes === null ? '-' : u.minutes < 120 ? `${fmt(u.minutes)} นาที` : `${fmt(Math.round(u.minutes / 60))} ชม.`}</td>
            <td class="r nw"><button type="button" class="btn sm" data-filter="${u.playerId}">ดูรายการ</button>${can('punish') && !u.bannedNow ? ` <button type="button" class="btn sm bad" data-ban="${u.playerId}" data-name="${esc(u.nickname)}" data-kind="">${icon('ban')}แบนอีกครั้ง</button>` : ''}</td></tr>`).join('')) })
          + '<p class="hint" style="margin:-4px 0 16px">แจ้งให้รู้ทุกครั้งที่ GM ปลดแบนที่ระบบกันโกงแบนอัตโนมัติไว้ · ไม่ได้จำกัดสิทธิ์ของทีมงาน</p>' : '')
          ((sum.autoUnbans || []).filter(u => !(state.me && state.me.owner && u.actor === state.me.name))))
        // [RECRIADO] (owner 2026-11-20 "แบนทั้งหมด แล้วอุดทุกช่องโหว่") new accounts on a banned cheater's address, still free: first on the page.
        // An older running server sends no `evaders`.
        + (sum.evaders && sum.evaders.length ? card({ title: `บัญชีหนีแบนที่ยังไม่ถูกแบน (${fmt(sum.evaders.length)} บัญชี · 72 ชม.)`, ico: 'alert', tone: 't-red', flush: true, cls: 'mb', body: tbl('<th>ผู้เล่น</th><th>มาจากบัญชีที่ถูกแบน</th><th class="r">สัญญาณโกงอื่น</th><th>ล่าสุด</th><th></th>',
          sum.evaders.map(t => `<tr class="go-row" data-player="${t.playerId}"><td><a class="link" href="#/player/${t.playerId}">${esc(t.nickname || 'ID ' + t.playerId)}</a><div class="small muted">ID ${esc(t.playerId)}${t.online ? ' · ' + tag('ออนไลน์', 'green') : ''}</div></td><td class="small">${esc(t.detail)}</td><td class="r">${t.signals ? `<b>${fmt(t.signals)}</b>` : '-'}</td><td class="small tn nw">${esc(dt(t.last))}</td>
            <td class="r nw"><button type="button" class="btn sm" data-filter="${t.playerId}">ดูรายการ</button>${can('punish') ? ` <button type="button" class="btn sm bad" data-ban="${t.playerId}" data-name="${esc(t.nickname)}" data-kind="ban-evade">${icon('ban')}แบน</button>` : ''}</td></tr>`).join('')) })
          + '<p class="hint" style="margin:-4px 0 16px">สมัครจาก IP เดียวกับบัญชีที่ถูกแบนเพราะโกง · IP อย่างเดียวไม่แบนอัตโนมัติ (เน็ตมือถือใช้ IP ร่วมกัน) แต่ถ้าหน้าเว็บของบัญชีนี้ขึ้นสัญญาณโปรระดับกลางแม้ครั้งเดียว (ภาพซ้อนจอ, ปืนไม่มีแรงดีด ฯลฯ) ระบบแบนทันที</p>' : '')
        // [RECRIADO] (2026-11-16) by the weight of the evidence (antiCheat.ts rankSuspects): an older running server sends no `ranked`
        + (sum.ranked && sum.ranked.length ? card({ title: 'ผู้ต้องสงสัยเรียงตามน้ำหนักหลักฐาน (24 ชม.)', ico: 'alert', tone: 't-red', flush: true, cls: 'mb', body: tbl('<th>ผู้เล่น</th><th class="r">คะแนน</th><th>หลักฐาน (จำนวนแถว)</th><th class="r">คนรีพอร์ต</th><th>ล่าสุด</th><th></th>',
          sum.ranked.map(t => `<tr class="go-row" data-player="${t.playerId}"><td><a class="link" href="#/player/${t.playerId}">${esc(t.nickname || 'ID ' + t.playerId)}</a><div class="small muted">ID ${esc(t.playerId)}${t.banned ? ' · ' + tag('ถูกแบนอยู่', 'red') : ''}</div></td><td class="r"><b>${fmt(t.score)}</b></td>
            <td class="small">${t.kinds.map(k => `${esc(k.kind === 'known-tool' ? 'พบตัวแปรของโปรแกรมช่วยเล่นในหน้าเว็บ' : kindText(k.kind))} <span class="muted">×${fmt(k.n)}</span>`).join('<br>')}</td><td class="r">${t.reporters ? fmt(t.reporters) : '-'}</td><td class="small tn nw">${esc(dt(t.last))}</td>
            <td class="r nw"><button type="button" class="btn sm" data-filter="${t.playerId}">ดูรายการ</button>${can('punish') && !t.banned ? ` <button type="button" class="btn sm bad" data-ban="${t.playerId}" data-name="${esc(t.nickname)}" data-kind="${esc(t.kinds[0] ? (t.kinds[0].kind === 'known-tool' ? 'unknown-global' : t.kinds[0].kind) : '')}">${icon('ban')}แบน</button>` : ''}</td></tr>`).join('')) })
          + '<p class="hint" style="margin:-4px 0 16px">คะแนนคิดจากชนิดหลักฐาน ไม่ใช่จำนวนแถว: หลักฐานจากหน้าเว็บของผู้เล่น (ตัวแปรโปร, วาดทะลุกำแพง, ภาพซ้อน, แก้แรงดีด) และคำสั่งปลอมที่เซิร์ฟเวอร์ปฏิเสธมีน้ำหนักมาก ชนิดที่พบในผู้เล่นหลายร้อยคนต่อวัน (วิ่งเร็ว, ไม่เสียเลือด, ระเบิดปลอม) แทบไม่นับ · เป็นรายชื่อให้ทีมงานดูก่อน ไม่ใช่การแบนอัตโนมัติ</p>' : '')
        + (sum.top.length ? card({ title: 'บัญชีที่มีรายการมากที่สุด (24 ชม., นับจำนวนแถว)', ico: 'alert', tone: 't-red', flush: true, cls: 'mb', body: tbl('<th>ผู้เล่น</th><th class="r">รายการ</th><th class="r">ถูกเตะ</th><th>ล่าสุด</th><th></th>',
          sum.top.map(t => `<tr class="go-row" data-player="${t.playerId}"><td><a class="link" href="#/player/${t.playerId}">${esc(t.nickname || 'ID ' + t.playerId)}</a> ${t.banned ? tag('ถูกแบนอยู่', 'red') : ''}</td><td class="r">${fmt(t.reports)}</td><td class="r">${fmt(t.kicks)}</td><td class="small tn nw">${esc(dt(t.last))}</td>
            <td class="r"><button type="button" class="btn sm" data-filter="${t.playerId}">ดูรายการ</button>${can('punish') && !t.banned ? ` <button type="button" class="btn sm bad" data-ban="${t.playerId}" data-name="${esc(t.nickname)}" data-kind="">${icon('ban')}แบน</button>` : ''}</td></tr>`).join('')) }) : '')
        + (sum.kinds.length ? `<p class="hint" style="margin:12px 0 16px">ชนิดที่พบ (24 ชม.): ${sum.kinds.filter(k => !WALL_KINDS.has(k.kind)).map(k => `${esc(kindText(k.kind))} ${fmt(k.reports)}${k.kicks ? ` (เตะ ${fmt(k.kicks)})` : ''}`).join(' · ')}</p>` : '');
      const banSw = $('#acAimBan'), banDays = $('#acAimBanDays');
      const saveAimBan = async (on, days, undo) => {
        try { toast((await api('/api/anticheat/aim-ban', { method: 'POST', body: { on, days } })).message); await summary(); } catch (e) { undo(); toast(e.message, true); }
      };
      if (banSw) banSw.onchange = async () => {
        const on = banSw.checked, days = Number(banDays?.value ?? sum.aimBanDays ?? 0), len = days ? `${days} วัน` : 'ถาวร';
        if (!(await modal({ title: on ? 'เปิดแบนอัตโนมัติ (โปรเล็ง)?' : 'ปิดแบนอัตโนมัติ (โปรเล็ง)?',
          text: on ? `แบน${len === 'ถาวร' ? 'ถาวร' : ' ' + len} ทันทีที่ในแมตช์เดียว ล็อกหัว/อกระยะไกลเกินเกณฑ์ และยิงก่อนรีโหลดเสร็จหรือยิงใส่คนหลังกำแพง (ไม่แบน GM และบัญชีที่เฝ้าดู)` : 'ระบบจะบันทึกรายงานอย่างเดียว ไม่แบน',
          ok: on ? 'เปิด' : 'ปิด', danger: on }))) { banSw.checked = !on; return; }
        await saveAimBan(on, days, () => { banSw.checked = !on; });
      };
      if (banDays) banDays.onchange = async () => {
        const days = Number(banDays.value), prev = String(sum.aimBanDays ?? 0);
        await saveAimBan(!!sum.aimBan, days, () => { banDays.value = prev; });
      };
      const sw = $('#acKick');
      if (sw) sw.onchange = async () => {
        const on = sw.checked;
        if (!(await modal({ title: on ? 'เปิดเตะอัตโนมัติ?' : 'ปิดเตะอัตโนมัติ?', text: on ? 'เตะบัญชีเมื่อเซิร์ฟเวอร์ยืนยันการปลอมช่องผู้เล่นซ้ำ รายงานจากเครื่องผู้เล่นและหัวห้องไม่สั่งเตะบัญชี (ไม่แบนอัตโนมัติ)' : 'ระบบจะบันทึกรายงานอย่างเดียว ไม่เตะบัญชีออก', ok: on ? 'เปิด' : 'ปิด', danger: !on }))) { sw.checked = !on; return; }
        try { toast((await api('/api/anticheat/settings', { method: 'POST', body: { autoKick: on } })).message); await summary(); } catch (e) { sw.checked = !on; toast(e.message, true); }
      };
    };
    const draw = () => {
      const box = $('#acList .card-b');
      if (!box) return;
      const shown = params.get('wall') === '1' ? rows : rows.filter(r => !WALL_KINDS.has(r.kind));
      box.innerHTML = shown.length ? tbl('<th>เวลา</th><th>ผู้เล่น</th><th>พบอะไร</th><th>รายละเอียด</th><th>ตรวจโดย</th><th>ผล</th><th></th>',
        shown.map(r => {
          const [sevText, sevTone] = CHEAT_SEVERITY[r.severity] || [r.severity, ''];
          const [actText, actTone] = CHEAT_ACTION[r.action] || [r.action, ''];
          const ev = r.evidence || {};
          return `<tr class="${r.reviewed ? 'muted' : ''}"><td class="small tn muted nw">${esc(dt(r.at))}</td>
          <td><a class="link" href="#/player/${r.playerId}">${esc(r.nickname || 'ID ' + r.playerId)}</a><div class="small muted">ID ${esc(r.playerId)}${r.online ? ' · ' + tag('ออนไลน์', 'green') : ''}${r.banned ? ' · ' + tag('ถูกแบนอยู่', 'red') : ''}</div></td>
          <td>${tag(esc(sevText), sevTone)}<div class="small" style="margin-top:4px">${esc(kindText(r.kind))}</div></td>
          <td class="small detail">${esc(r.detail || '-')}${ev.repeats ? `<div class="muted">ซ้ำอีก ${fmt(ev.repeats)} ครั้งใน 10 วินาที</div>` : ''}${ev.strikes != null ? `<div class="muted">คะแนนผิดปกติสะสม ${fmt(ev.strikes)}</div>` : ''}${r.kind === 'behaviour' || r.kind === 'behaviour-ban' ? behaviourText(ev) : ''}${r.room != null ? `<div class="muted">ห้อง ${r.room + 1}${r.map != null ? ` · แมพ ${esc(r.map)}` : ''}</div>` : ''}</td>
          <td class="small nw">${esc(CHEAT_SOURCE[r.source] || r.source)}${r.reporter ? `<div class="muted"><a class="link" href="#/player/${r.reporterId}">${esc(r.reporter)}</a></div>` : ''}</td>
          <td class="nw">${actText ? tag(esc(actText), actTone) : ''}${r.reviewed ? `<div class="small muted">ตรวจแล้ว</div>` : ''}</td>
          <td class="r nw">${can('punish') && !r.banned ? `<button type="button" class="btn sm bad" data-ban="${r.playerId}" data-name="${esc(r.nickname)}" data-kind="${esc(r.kind)}">${icon('ban')}แบน</button> ` : ''}${can('punish') && r.online ? `<button type="button" class="btn sm" data-kick="${r.playerId}" data-name="${esc(r.nickname)}">${icon('door')}เตะ</button> ` : ''}
            <button type="button" class="btn sm ${r.reviewed ? 'plain' : 'good'}" data-rev="${r.id}" data-on="${r.reviewed ? 0 : 1}">${icon('check')}${r.reviewed ? 'ยกเลิก' : 'ตรวจแล้ว'}</button>
            <button type="button" class="btn sm plain" data-del="${r.id}" title="ลบรายงานนี้">${icon('trash')}</button></td></tr>`;
        }).join(''))
        : empty(filter.player ? 'ไม่มีรายการของผู้เล่นคนนี้ตามตัวกรอง' : 'ยังไม่มีรายการ — ระบบจะบันทึกเองเมื่อตรวจพบความผิดปกติในแมตช์', 'check');
    };
    const more = async (reset = false) => {
      if (reset) { page = 0; rows = []; }
      let next;
      try { next = await api(`/api/anticheat?${query()}`); } catch (e) { if ($('#acList')) $('#acList .card-b').innerHTML = `<div class="err-box">${esc(notReady(e))}</div>`; return; }
      rows = rows.concat(next); page++;
      if (!$('#acMore')) return;
      $('#acMore').disabled = next.length < 50;
      $('#acMore').classList.toggle('hidden', rows.length === 0);
      draw();
    };
    const sync = () => G.setQuery('care/anticheat', `severity=${filter.severity}${filter.player ? `&player=${filter.player}` : ''}${filter.reviewed ? `&reviewed=${filter.reviewed}` : ''}`);
    $('#acMore').onclick = () => more().catch(e => toast(e.message, true));
    $('#acReload').onclick = () => Promise.all([summary(), more(true)]).catch(e => toast(e.message, true));
    $('#acPlayer').onchange = () => { filter.player = $('#acPlayer').value.replace(/\D/g, ''); $('#acPlayer').value = filter.player; sync(); more(true).catch(e => toast(e.message, true)); };
    el.onclick = async e => {
      const sev = e.target.closest('[data-sev]');
      if (sev) { filter.severity = sev.dataset.sev; $$('[data-sev]', el).forEach(b => b.classList.toggle('on', b === sev)); sync(); await more(true); return; }
      const revf = e.target.closest('[data-revf]');
      if (revf) { filter.reviewed = revf.dataset.revf; $$('[data-revf]', el).forEach(b => b.classList.toggle('on', b === revf)); sync(); await more(true); return; }
      const f = e.target.closest('[data-filter]');
      if (f) { filter.player = f.dataset.filter; $('#acPlayer').value = filter.player; sync(); await more(true); return; }
      const ban = e.target.closest('[data-ban]');
      if (ban) { await banFromReport({ playerId: ban.dataset.ban, nickname: ban.dataset.name, kind: ban.dataset.kind || 'cheat' }, () => Promise.all([summary(), more(true)])); return; }
      const kick = e.target.closest('[data-kick]');
      if (kick) {
        if (await modal({ title: `เตะ ${kick.dataset.name || 'ID ' + kick.dataset.kick} ออกจากเกม?`, text: 'หลุดออกไปหน้าล็อกอินทันที แต่ไม่ได้แบน', ok: 'เตะออก', danger: true }))
          await act(kick, () => api(`/api/players/${kick.dataset.kick}/kick`, { method: 'POST', body: {} }), () => more(true));
        return;
      }
      const mark = e.target.closest('[data-rev]');
      if (mark) { await act(mark, () => api(`/api/anticheat/${mark.dataset.rev}/reviewed`, { method: 'POST', body: { reviewed: mark.dataset.on === '1' } }), () => Promise.all([summary(), more(true)])); return; }
      const del = e.target.closest('[data-del]');
      if (del && await modal({ title: `ลบรายงานโกง #${del.dataset.del}?`, text: 'ลบออกจากรายการถาวร (ประวัติการทำงาน GM ยังเก็บไว้)', ok: 'ลบ', danger: true }))
        await act(del, () => api(`/api/anticheat/${del.dataset.del}`, { method: 'DELETE' }), () => { rows = rows.filter(r => r.id !== del.dataset.del); draw(); });
    };
    await Promise.all([summary(), more()]);
    every(15000, () => { if (!busyTyping()) summary().catch(() => {}); });
  });

  // ------------------------------------------------------------------ player reports

  G.page('care/reports', async ({ el }) => {
    let page = 0, rows = [];
    el.innerHTML = card({ flush: true, id: 'repList', body: loading }) + '<div class="pager"><button type="button" class="btn sm" id="repMore">โหลดเพิ่ม</button></div>';
    const draw = () => {
      $('#repList .card-b').innerHTML = rows.length ? tbl('<th>เวลา</th><th>ผู้ถูกรายงาน</th><th>เรื่อง</th><th>ข้อความ</th><th>ผู้รายงาน</th><th></th>', rows.map(r => `<tr>
          <td class="small tn muted nw">${esc(dt(r.at))}</td>
          <td><a class="link" href="#/player/${r.playerId}">${esc(r.nickname || 'ID ' + r.playerId)}</a><div class="small muted">ถูกรายงานรวม ${fmt(r.reportedCount)} ครั้ง</div></td>
          <td>${tag(esc(REPORT_TYPES[r.type] || 'อื่น ๆ'), 'red')}</td><td class="small detail">${esc(r.message || '-')}${r.context?.length ? `<details><summary>หลักฐานแชต ${r.context.length} บรรทัด</summary>${r.context.map(line=>`<div>${esc(dt(new Date(line.t).toISOString()))} · <b>${esc(line.nick)}</b>: ${esc(line.text)}</div>`).join('')}</details>` : ''}</td>
          <td class="small"><a class="link" href="#/player/${r.reporterId}">${esc(r.reporter || 'ID ' + r.reporterId)}</a></td>
          <td class="r"><a class="btn sm bad" href="#/player/${r.playerId}/punish">${icon('ban')}ลงโทษ</a></td></tr>`).join(''))
        : empty('ยังไม่มีรายงานจากผู้เล่น', 'check');
    };
    const more = async () => {
      const next = await api(`/api/reports?page=${page}`);
      rows = rows.concat(next); page++;
      if (!$('#repMore')) return;
      $('#repMore').disabled = next.length < 100;
      $('#repMore').classList.toggle('hidden', rows.length === 0);
      draw();
    };
    $('#repMore').onclick = () => more().catch(e => toast(e.message, true));
    await more();
  });

  // ------------------------------------------------------------------ bug reports

  G.page('care/bugs', async ({ el }) => {
    let page = 0, rows = [];
    el.innerHTML = card({ flush: true, id: 'bugList', body: loading }) + '<div class="pager"><button type="button" class="btn sm" id="bugMore">โหลดเพิ่ม</button></div>';
    const draw = () => {
      $('#bugList .card-b').innerHTML = rows.length ? rows.map(b => `<div class="bug">
          <div class="row"><b>#${esc(b.id)}</b><span class="muted small tn">${esc(dt(b.at))}</span>
            ${b.playerId ? `<a class="link" href="#/player/${b.playerId}">${esc(b.nickname || 'ID ' + b.playerId)}</a>` : `<span>${esc(b.nickname || '-')}</span>`}
            <span class="grow"></span><button type="button" class="btn sm bad" data-delbug="${esc(b.id)}">${icon('trash')}ลบ</button></div>
          <p class="bug-text">${esc(b.text)}</p>
          <div class="chips">${[b.map && `แมพ ${b.map}`, b.mode && `โหมด ${b.mode}`, b.room != null && `ห้อง ${b.room + 1}`, b.ping != null && `ปิง ${b.ping} ms`, b.fps != null && `FPS ${b.fps}`, b.role && `P2P ${b.role}`, b.build && `บิลด์ ${b.build}`]
            .filter(Boolean).map(x => `<span class="chip">${esc(x)}</span>`).join('')}</div>
          ${b.errors ? `<details style="margin-top:10px"><summary class="small muted">ข้อผิดพลาดในเบราว์เซอร์ของผู้เล่น</summary><pre class="mono small">${esc(JSON.stringify(b.errors, null, 2))}</pre></details>` : ''}
          ${b.agent ? `<div class="small muted" style="margin-top:8px">${esc(b.agent)}</div>` : ''}</div>`).join('')
        : empty('ยังไม่มีรายงานบั๊ก', 'check');
    };
    const more = async () => {
      const next = await api(`/api/bugs?page=${page}`);
      rows = rows.concat(next); page++;
      if (!$('#bugMore')) return;
      $('#bugMore').disabled = next.length < 50;
      $('#bugMore').classList.toggle('hidden', rows.length === 0);
      draw();
    };
    $('#bugMore').onclick = () => more().catch(e => toast(e.message, true));
    el.onclick = async e => {
      const del = e.target.closest('[data-delbug]');
      if (del && await modal({ title: `ลบรายงานบั๊ก #${del.dataset.delbug}?`, ok: 'ลบ', danger: true }))
        await act(del, () => api(`/api/bugs/${del.dataset.delbug}`, { method: 'DELETE' }), () => { rows = rows.filter(r => r.id !== del.dataset.delbug); draw(); });
    };
    await more();
  });

  // ------------------------------------------------------------------ frame reports from the players' machines (game-server/src/game/perfReports.ts)

  G.page('care/perf', async ({ el }) => {
    let page = 0, rows = [];
    const n1 = v => (v == null ? '-' : Number(v) >= 100 ? Math.round(v).toString() : Number(v).toFixed(1));
    // the client's hitch causes (src/game/perfWindow.ts hitchCause): "wait" and "jank" are the phone split of what used to be "other"
    const CAUSE = { shader: 'คอมไพล์เชดเดอร์', texture: 'อัปโหลดเท็กเจอร์', geometry: 'อัปโหลดโมเดล', gpu: 'การ์ดจอไม่ทัน', logic: 'ลอจิก/ฟิสิกส์', draw: 'ส่งงานวาด', net: 'รับข้อมูลเน็ต', res: 'เปลี่ยนความละเอียด', fx: 'เอฟเฟกต์เกิดพร้อมกัน', gc: 'เก็บขยะหน่วยความจำ (GC)', wait: 'รอการ์ดจอ/เบราว์เซอร์', jank: 'จาวาสคริปต์ค้าง', other: 'เบราว์เซอร์/อื่น' };
    const TIER = { high: 'แรง', mid: 'กลาง', low: 'อ่อน' }; // src/gameplay/gpuTier.ts
    const causeChips = c => (c ? Object.entries(c).filter(([, v]) => v > 0).sort((a, b) => b[1] - a[1]).map(([k, v]) => `<span class="chip">${esc(CAUSE[k] || k)} ${fmt(v)}</span>`).join('') : '');
    const causeLine = c => Object.entries(c || {}).filter(([, v]) => v > 0).sort((a, b) => b[1] - a[1]).map(([k, v]) => `${esc(CAUSE[k] || k)} ${fmt(v)}`).join(' · ') || '-';
    const longCell = r => (r.longTasks == null ? '-' : `${fmt(r.longTasks)}${r.longMs ? ` <span class="muted">(${n1(r.longMs)} ms)</span>` : ''}`);
    const heapCell = r => (r.heapGrowMb == null ? '-' : `${r.heapGrowMb > 0 ? '+' : ''}${n1(r.heapGrowMb)} MB`);
    el.innerHTML = `<p class="hint" style="margin-bottom:16px">ทุกเครื่องที่เล่นออนไลน์ส่งรายงานเองทุก 60 วินาทีของแมตช์ และตอนจบแมตช์ — "กระตุก" = เฟรมที่จอรอเกิน 50 ms พร้อมสาเหตุที่เกมวัดได้ · มือถือวัดเวลาการ์ดจอไม่ได้ จึงแยกเป็น "รอการ์ดจอ/เบราว์เซอร์" (เกมว่างอยู่) กับ "จาวาสคริปต์ค้าง" (เธรดหลักยุ่ง หรือเบราว์เซอร์รายงานงานค้างในช่วงนั้น) · "รับข้อมูลเน็ต" = ตัวรับแพ็กเก็ตกินเวลาว่างไปครึ่ง · "เปลี่ยนความละเอียด" = กระตุกใน 0.6 วิหลังปรับความละเอียด · "เอฟเฟกต์เกิดพร้อมกัน" = เอฟเฟกต์เริ่ม 3+ ชิ้นในเฟรมเดียว · "เก็บขยะหน่วยความจำ" = heap ของ JS ลดลง 2 MB+ ระหว่างสองเฟรม (Chrome/Android เท่านั้น) · "งานค้าง" = งานบนเธรดหลักที่เกิน 50 ms ใน 1 นาที (เฉพาะ Chrome/Edge) · "heap" = หน่วยความจำ JS ที่โตขึ้นใน 1 นาที (ติดลบ = GC เก็บไปแล้ว) · เก็บไว้ 14 วัน</p>
      <div id="perfSum">${loading}</div>` + card({ flush: true, id: 'perfList', title: 'รายงานล่าสุด', body: loading }) + '<div class="pager"><button type="button" class="btn sm" id="perfMore">โหลดเพิ่ม</button></div>';
    const summary = async () => {
      const s = await api('/api/perf/summary');
      if (!el.isConnected || !$('#perfSum')) return;
      const stat = (h, v, d) => `<section class="card"><div class="card-b"><small class="muted">${esc(h)}</small><div style="font-size:26px;font-weight:700;line-height:1.2">${esc(v)}</div><small class="muted">${esc(d)}</small></div></section>`;
      $('#perfSum').innerHTML = `<div class="grid fill" style="margin-bottom:16px">${[
        stat('รายงาน 24 ชม.', fmt(s.reports), `${fmt(s.players)} ผู้เล่น · ${fmt(Math.round((s.secs || 0) / 60))} นาทีที่เล่น`),
        stat('FPS กลาง', n1(s.fpsMedian), `1% ต่ำ ${n1(s.lowMedian)}`),
        stat('ต่ำกว่า 50 FPS', s.reports ? `${Math.round(s.under50 * 100)}%` : '-', 'ของรายงานทั้งหมด'),
        stat('กระตุก / นาที', n1(s.hitchesPerMin), `รวม ${fmt(s.hitches)} ครั้ง`)].join('')}</div>`
        + (s.gpus.length ? card({ title: 'ตามการ์ดจอ (24 ชม.)', flush: true, cls: 'mb', body: tbl('<th>การ์ดจอ</th><th>เครื่อง</th><th class="r">รายงาน</th><th class="r">ผู้เล่น</th><th class="r">FPS กลาง</th><th class="r">1% ต่ำ</th><th class="r">กระตุก/นาที</th><th class="r">งานค้าง/นาที</th><th class="r">CPU ms</th><th class="r">GPU ms</th>',
          s.gpus.map(g => `<tr><td>${esc(g.gpu)}</td><td>${g.mobile ? 'มือถือ' : 'PC'}</td><td class="r">${fmt(g.reports)}</td><td class="r">${fmt(g.players)}</td><td class="r">${n1(g.fpsMedian)}</td><td class="r">${n1(g.lowMedian)}</td><td class="r">${n1(g.hitchesPerMin)}</td><td class="r">${g.longMedian == null ? '-' : n1(g.longMedian)}</td><td class="r">${n1(g.cpuMedian)}</td><td class="r">${g.gpuMedian == null ? '-' : n1(g.gpuMedian)}</td></tr>`).join('')) }) : '')
        + (s.causes && Object.keys(s.causes).length ? `<p class="hint" style="margin:12px 0 16px">สาเหตุที่กระตุก (24 ชม.) — มือถือ: ${causeLine(s.causesMobile)}<br>PC: ${causeLine(s.causesPc)}</p>` : '');
    };
    const draw = () => {
      const box = $('#perfList .card-b');
      if (!box) return;
      box.innerHTML = rows.length ? tbl('<th>เวลา</th><th>ผู้เล่น</th><th>การ์ดจอ</th><th class="r">FPS</th><th class="r">1% ต่ำ</th><th class="r">แย่สุด</th><th class="r">กระตุก</th><th>สาเหตุ</th><th class="r">งานค้าง</th><th class="r">heap</th><th class="r">CPU / GPU ms</th><th class="r">draw / สามเหลี่ยม</th><th>ขนาดภาพ</th><th>แมพ</th>',
        rows.map(r => `<tr><td class="nw tn">${esc(dt(r.at))}</td><td>${r.playerId ? `<a class="link" href="#/player/${r.playerId}">${esc(r.nickname || 'ID ' + r.playerId)}</a>` : esc(r.nickname || '-')}</td>
          <td title="${esc(r.gpuRaw || '')}">${esc(r.gpu || '?')}${r.tier ? ` <span class="muted" title="ระดับการ์ดจอที่เกมจัดให้">(${esc(TIER[r.tier] || r.tier)})</span>` : ''}${r.mobile ? ' · มือถือ' : ''}</td><td class="r">${n1(r.fps)}</td><td class="r">${n1(r.fpsLow)}</td><td class="r nw">${n1(r.worst)} ms</td>
          <td class="r nw">${fmt(r.hitches)}${r.visChanges ? ` <span class="muted" title="สลับแอป/ซ่อนแท็บ ${r.visChanges} ครั้งในช่วงนี้">⇄${fmt(r.visChanges)}</span>` : ''}</td><td><div class="chips">${causeChips(r.causes)}</div></td>
          <td class="r nw">${longCell(r)}</td><td class="r nw">${heapCell(r)}</td>
          <td class="r nw">${n1(r.cpu)} / ${r.gpuMs == null ? '-' : n1(r.gpuMs)}</td><td class="r nw">${fmt(r.calls)} / ${fmt(r.tris)}</td><td class="nw">${r.res ? `${r.res[0]}×${r.res[1]}` : '-'}${r.scale != null && r.scale < 1 ? ` (${Math.round(r.scale * 100)}%)` : ''}</td>
          <td class="nw">${esc(r.map || '-')}${r.bots ? ` · บอท ${r.bots}` : ''}${r.players ? ` · ${r.players} คน` : ''}</td></tr>`).join(''))
        : empty('ยังไม่มีรายงาน — จะมาเองเมื่อผู้เล่นออนไลน์เล่นครบ 60 วินาที', 'chart');
    };
    const more = async () => {
      const next = await api(`/api/perf?page=${page}`);
      rows = rows.concat(next); page++;
      if (!$('#perfMore')) return;
      $('#perfMore').disabled = next.length < 50;
      $('#perfMore').classList.toggle('hidden', rows.length === 0);
      draw();
    };
    $('#perfMore').onclick = () => more().catch(e => toast(e.message, true));
    await Promise.all([summary(), more()]);
  });
})();
