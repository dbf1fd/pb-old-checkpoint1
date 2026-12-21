// [RECRIADO] (owner 2026-11-15) Top-donate welcome: the look (A-D) of each place, on/off and the repeat gap. The previews are drawn
// by the game's own artwork module and CSS (served by gm/server.ts), so what the GM picks is what players see.
import { topDonateWelcomeMarkup, topDonateWelcomeScale } from './top-donate-welcome-art.js';
const G = window.GM;
const { $, $$, api, esc, icon, act, toast } = G;

const SAMPLE = ['', 'ꜱᴋʏ•ᴋɪɴɢ', 'ชาเย็นหวานน้อย', 'IronFalcon'];
const TEXT = place => ({ kicker: 'TOP DONATE', title: `ผู้สนับสนุนอันดับ ${place}`, entered: 'เข้าสู่เซิร์ฟเวอร์แล้ว', thanks: 'ขอบคุณที่ร่วมสนับสนุนเซิร์ฟเวอร์ของเรา' });
let seed = 0;

/** one card drawn into `box` (a 16:9 frame standing for a 1280x720 game screen) */
function drawCard(box, place, style, nick) {
  box.querySelectorAll('.tdw').forEach(n => n.remove());
  const root = document.createElement('section');
  root.className = 'tdw'; root.dataset.style = style; root.dataset.place = String(place);
  root.innerHTML = topDonateWelcomeMarkup({ place, style }, `gmtdw${++seed}_`);
  const t = TEXT(place);
  const fill = (sel, text) => root.querySelectorAll(sel).forEach(el => { el.textContent = text; });
  fill('.tdw-kicker', t.kicker); fill('.tdw-title', t.title); fill('.tdw-entered', t.entered); fill('.tdw-thanks', t.thanks); fill('.tdw-nick', nick || SAMPLE[place]);
  root.querySelectorAll('.tdw-clan').forEach(el => { el.hidden = true; });
  // a sample rank cell from the game's rank sheet (in the game it is the player's own rank)
  root.querySelectorAll('[data-rank]').forEach(el => { const i = document.createElement('i'); i.className = 'tdw-rank'; i.style.background = 'url(assets/ui/cross/atlas/interface_level_icon.png) -144px -96px no-repeat'; el.replaceWith(i); });
  box.append(root);
  const width = box.clientWidth || 320;
  box.style.setProperty('--tdw-scale', String(topDonateWelcomeScale(style, 1280, 720) * width / 1280));
  void root.offsetWidth; root.classList.add('tdw-in');
}

G.page('system/top-donate-welcome', async ({ el, acts }) => {
  let data = await api('/api/settings/top-donate-welcome');
  let draft = { enabled: data.enabled, styles: [...data.styles], cooldownHours: data.cooldownHours };
  acts.innerHTML = `<button type="button" class="btn" data-tdw-replay>${icon('sync')}เล่นตัวอย่างซ้ำ</button><button type="button" class="btn go lg" data-tdw-save disabled>${icon('check')}บันทึกและใช้ทันที</button>`;
  const changed = () => draft.enabled !== data.enabled || draft.cooldownHours !== data.cooldownHours || draft.styles.some((s, i) => s !== data.styles[i]);
  const when = ms => ms ? new Date(ms).toLocaleString('th-TH') : 'ยังไม่เคย';
  const lookName = id => data.looks.find(l => l.id === id)?.name || id;

  function draw() {
    el.innerHTML = `<div class="showroom-selection" data-tdw-status></div>
      <p class="hint">ผู้เล่นที่ติดท็อป 1–3 ของยอดเติมเงินสะสม (ลำดับเดียวกับกระดานอันดับเติมเงิน) เข้าเซิร์ฟเวอร์ → ประกาศกลางจอให้ทุกคนที่อยู่ในล็อบบี้หรือห้องเห็น · คนที่กำลังเล่นแมตช์ไม่เห็น (ไม่บังจอ)
        <br>กดปุ่ม “ออกจากระบบ” ในเกมแล้วเข้าใหม่ = ประกาศทันที · กันเด้งซ้ำ: กลับจากแมตช์ รีเฟรชหน้า ปิดแอป หรือหลุดแล้วเข้าใหม่ภายใน 10 นาที ไม่นับเป็นการเข้าเซิร์ฟ (รีสตาร์ตเซิร์ฟที่ปิดไม่ถึง 10 นาทีก็ไม่นับ) · ตั้ง 0 ชั่วโมง = ประกาศทุกครั้งที่เข้าเกมจริง</p>
      <div class="card tdw-gm-settings">
        <label class="field"><span>สถานะ</span><select data-tdw-enabled><option value="1" ${draft.enabled ? 'selected' : ''}>เปิดประกาศ</option><option value="0" ${!draft.enabled ? 'selected' : ''}>ปิดประกาศ</option></select></label>
        <label class="field"><span>ประกาศคนเดิมซ้ำได้อีกเมื่อผ่านไป (ชั่วโมง · 0 = ทุกครั้งที่เข้าเกม)</span><input type="number" data-tdw-cooldown min="${data.cooldownMin}" max="${data.cooldownMax}" step="1" value="${draft.cooldownHours}"></label>
        <div class="tdw-gm-top"><span>ท็อป 3 ตอนนี้</span>${data.top.length ? data.top.map(t => `<div><b>อันดับ ${t.place}</b> ${esc(t.nickname || `#${t.playerId}`)} <small>${t.online ? '· ออนไลน์' : ''} · ประกาศล่าสุด ${esc(when(t.lastShown))}</small></div>`).join('') : '<div class="hint">ยังไม่มีผู้เติมเงิน</div>'}</div>
      </div>
      ${[1, 2, 3].map(place => `<section class="tdw-gm-place" data-place="${place}"><h3>อันดับ ${place} <small>${['', 'ทอง', 'เงิน', 'ทองแดง'][place]}</small></h3>
        <div class="sb-grid tdw-gm-grid" role="radiogroup" aria-label="แบบประกาศอันดับ ${place}">
        ${data.looks.map(look => `<label class="sb-option" data-tdw-option="${place}-${look.id}">
          <input type="radio" name="tdw-${place}" value="${look.id}" ${draft.styles[place - 1] === look.id ? 'checked' : ''}>
          <div class="tdw-gm-preview" data-tdw-preview="${place}-${look.id}"></div>
          <span class="showroom-caption"><b><span class="sb-letter">${look.id}</span>${esc(look.name)}</b><small>${esc(look.description)}</small><span class="showroom-active">กำลังใช้งาน</span></span>
        </label>`).join('')}</div></section>`).join('')}
      <div class="card tdw-gm-test"><h3>ส่งตัวอย่างเข้าเกม</h3>
        <p class="hint">ส่งให้ผู้เล่นที่ออนไลน์อยู่คนเดียว (เช่นบัญชีของคุณเอง) เพื่อดูของจริงในเกม · ใช้ชื่อของผู้เล่นคนนั้นเป็นชื่อในประกาศ · ไม่นับเป็นการประกาศจริง</p>
        <div class="row"><label class="field"><span>ชื่อในเกม</span><input data-tdw-test-nick maxlength="32" placeholder="ชื่อตัวละคร"></label>
        <label class="field"><span>อันดับ</span><select data-tdw-test-place>${[1, 2, 3].map(p => `<option value="${p}">อันดับ ${p}</option>`).join('')}</select></label>
        <label class="field"><span>แบบ</span><select data-tdw-test-style>${data.looks.map(l => `<option value="${l.id}">${l.id} · ${esc(l.name)}</option>`).join('')}</select></label>
        <button type="button" class="btn" data-tdw-test>${icon('megaphone')}ส่งตัวอย่าง</button></div></div>`;
    paint(); previews();
  }
  function previews() {
    $$('[data-tdw-preview]', el).forEach(box => { const [place, style] = box.dataset.tdwPreview.split('-'); drawCard(box, Number(place), style); });
  }
  function paint() {
    const status = $('[data-tdw-status]', el);
    if (status) status.textContent = `ที่ใช้อยู่: ${data.enabled ? 'เปิด' : 'ปิด'} · อันดับ 1 แบบ ${data.styles[0]} (${lookName(data.styles[0])}) · อันดับ 2 แบบ ${data.styles[1]} (${lookName(data.styles[1])}) · อันดับ 3 แบบ ${data.styles[2]} (${lookName(data.styles[2])}) · ${data.cooldownHours ? `ซ้ำได้ทุก ${data.cooldownHours} ชม.` : 'ประกาศทุกครั้งที่เข้าเกม'}${changed() ? ' — มีการแก้ไข กด “บันทึกและใช้ทันที”' : ''}`;
    $$('[data-tdw-option]', el).forEach(card => {
      const [place, style] = card.dataset.tdwOption.split('-');
      card.classList.toggle('on', draft.styles[place - 1] === style);
      card.classList.toggle('saved', data.styles[place - 1] === style);
    });
    $('[data-tdw-save]').disabled = !changed();
  }
  el.onchange = e => {
    const t = e.target;
    if (t.matches('input[type=radio][name^="tdw-"]')) draft.styles[Number(t.name.slice(4)) - 1] = t.value;
    else if (t.matches('[data-tdw-enabled]')) draft.enabled = t.value === '1';
    else if (t.matches('[data-tdw-cooldown]')) draft.cooldownHours = Number(t.value);
    paint();
  };
  el.oninput = e => { if (e.target.matches('[data-tdw-cooldown]')) { draft.cooldownHours = Number(e.target.value); paint(); } };
  el.onclick = e => {
    const test = e.target.closest('[data-tdw-test]');
    if (!test) return;
    const nickname = $('[data-tdw-test-nick]', el).value.trim();
    if (!nickname) { toast('กรุณาใส่ชื่อในเกมของผู้เล่นที่ออนไลน์อยู่', true); return; }
    act(test, () => api('/api/settings/top-donate-welcome/test', { method: 'POST', body: { nickname, place: Number($('[data-tdw-test-place]', el).value), style: $('[data-tdw-test-style]', el).value } }));
  };
  $('[data-tdw-replay]').onclick = previews;
  $('[data-tdw-save]').onclick = e => {
    const body = { ...draft, styles: [...draft.styles], revision: data.revision };
    act(e.target.closest('button'), () => api('/api/settings/top-donate-welcome', { method: 'POST', body }), async () => {
      data = await api('/api/settings/top-donate-welcome');
      draft = { enabled: data.enabled, styles: [...data.styles], cooldownHours: data.cooldownHours };
    }).then(paint);
  };
  draw();
});
