'use strict';
// [RECRIADO] One persistent Discord invitation shared by PC and mobile lobby shortcuts.
(() => {
  const { $, api, esc, icon, card, act } = window.GM;
  window.GM.page('system/community-links', async ({ el, acts }) => {
    const data = await api('/api/settings/community-links');
    let saved = data.discordUrl, busy = false;
    acts.innerHTML = `<button type="button" class="btn go lg" id="communitySave" disabled>${icon('check')}บันทึกลิงก์ Discord</button>`;
    el.innerHTML = card({ title: 'ปุ่ม Discord ในเกม', ico: 'message', body:
      `<form id="communityForm"><label class="field"><span>ลิงก์เชิญ Discord</span>
       <input id="communityDiscord" type="url" value="${esc(saved)}" placeholder="https://discord.gg/pbmobile-th" maxlength="240" required autocomplete="off" spellcheck="false" aria-describedby="communityHint"></label>
       <p class="hint mt" id="communityHint">ใช้ลิงก์ https://discord.gg/รหัส หรือ https://discord.com/invite/รหัส แนะนำลิงก์เชิญที่ไม่หมดอายุ</p></form>
       <div class="row mt"><a class="btn" id="communityPreview" href="${esc(saved)}" target="_blank" rel="noopener noreferrer">เปิดลิงก์ที่บันทึกไว้</a></div>
       <p class="hint mt">บันทึกแล้วปุ่ม Discord บนคอมและมือถือใช้ลิงก์ใหม่ทันที รวมถึงผู้เล่นที่เปิดล็อบบี้ค้างไว้</p>
       <p class="hint">ไม่ต้องรีสตาร์ตเกม ค่าที่บันทึกยังอยู่หลังรีสตาร์ตเซิร์ฟเวอร์</p>` });
    const input = $('#communityDiscord', el), button = $('#communitySave', acts);
    const paint = () => { input.disabled = busy; button.disabled = busy || input.value.trim() === saved; };
    const save = async event => {
      event.preventDefault();
      if (busy || !$('#communityForm', el).reportValidity()) return;
      const discordUrl = input.value.trim(); busy = true; paint();
      await act(button, () => api('/api/settings/community-links', { method: 'POST', body: { discordUrl } }), result => {
        saved = result.discordUrl; input.value = saved; $('#communityPreview', el).href = saved;
      });
      busy = false; paint();
    };
    input.oninput = paint;
    $('#communityForm', el).onsubmit = save;
    button.onclick = save;
    paint();
  });
})();
