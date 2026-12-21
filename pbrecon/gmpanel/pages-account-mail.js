'use strict';
(() => {
  const { $, api, card, icon, act } = window.GM;
  const endpoint = '/api/settings/account-mail';
  window.GM.page('system/account-mail', async ({ el }) => {
    let saved = await api(endpoint), busy = false;
    el.innerHTML = `<div class="grid g2">${card({ title: 'บัญชีผู้ส่ง', ico: 'message', body: `
      <form class="stack" id="accountMailForm">
        <label class="field"><span>ผู้ให้บริการส่งเมล</span>
          <select name="provider"><option value="gmail">Gmail / Google Workspace</option><option value="resend">Resend</option></select></label>
        <label class="field"><span>อีเมลผู้ส่ง</span>
          <input name="sender" type="email" maxlength="254" placeholder="name@gmail.com" autocomplete="off" spellcheck="false" required></label>
        <label class="field"><span id="accountMailPassLabel"></span>
          <input name="password" type="password" maxlength="203" autocomplete="new-password" aria-describedby="accountMailPassHint"></label>
        <div class="hint" id="accountMailPassHint"></div>
        <a id="accountMailKeyLink" target="_blank" rel="noopener noreferrer"></a>
        <label class="field"><span>URL เว็บเกมสำหรับแสดงโลโก้ในอีเมล</span>
          <input name="origin" type="url" placeholder="https://game.example.com" autocomplete="off" spellcheck="false" aria-describedby="accountMailUrlHint"></label>
        <div class="hint" id="accountMailUrlHint">เว้นว่างหรือใช้ localhost เพื่อใช้โลโก้จาก shootingpoint.xyz ผู้เล่นกดค้างที่รหัส 6 หลักเพื่อคัดลอกในอีเมลได้เลย</div>
        <div><button class="btn go" type="submit" id="saveAccountMail">${icon('check')}บันทึกการตั้งค่า</button></div>
      </form>` })}${card({ title: 'ทดสอบส่งอีเมล', ico: 'message', body: `
      <div class="stack"><p id="accountMailTestHint"></p>
        <div><button class="btn" type="button" id="testAccountMail">ส่งเมลทดสอบ</button></div>
        <div class="hint" id="accountMailResult" role="status"></div>
      </div>` })}</div>`;
    const form = $('#accountMailForm', el);
    const { provider, sender, password, origin } = form.elements;
    const save = $('#saveAccountMail', el), test = $('#testAccountMail', el), result = $('#accountMailResult', el);
    const load = () => {
      provider.value = saved.provider || 'gmail';
      sender.value = saved.sender;
      origin.value = saved.origin;
      password.value = '';
    };
    const paint = () => {
      const switching = provider.value !== (saved.provider || 'gmail');
      const resend = provider.value === 'resend';
      const changedSender = sender.value.trim().toLowerCase() !== saved.sender.trim().toLowerCase();
      const dirty = switching || changedSender || !!password.value || origin.value.trim() !== saved.origin;
      provider.disabled = busy || !saved.provider || saved.managed.provider;
      sender.readOnly = busy || (!switching && saved.managed.sender);
      origin.readOnly = busy || saved.managed.origin;
      password.disabled = busy || (!switching && saved.managed.password);
      password.required = switching || !saved.hasPassword || changedSender;
      $('#accountMailPassLabel', el).textContent = resend ? 'API key ของ Resend' : 'รหัสผ่านสำหรับแอป 16 ตัว';
      const keyLink = $('#accountMailKeyLink', el);
      keyLink.href = resend ? 'https://resend.com/api-keys' : 'https://myaccount.google.com/apppasswords';
      keyLink.textContent = resend ? 'จัดการคีย์ส่งเมลใน Resend ↗' : 'สร้างรหัสผ่านสำหรับแอปในบัญชี Google ↗';
      $('#accountMailPassHint', el).textContent = password.disabled && !busy ? 'กำหนดข้อมูลยืนยันตัวตนจาก environment ของเซิร์ฟเวอร์'
        : !password.required ? 'เว้นว่างเพื่อใช้ข้อมูลที่บันทึกไว้'
        : resend ? 'ใช้คีย์ Sending access ของโดเมนผู้ส่ง' : 'ใช้รหัสผ่านสำหรับแอปของบัญชี Google ผู้ส่ง';
      save.disabled = busy || !dirty;
      test.disabled = busy || dirty || !saved.configured;
      $('#accountMailTestHint', el).textContent = dirty ? 'บันทึกการตั้งค่าก่อนส่งเมลทดสอบ'
        : saved.configured ? 'ส่งเมลทดสอบไปยังกล่องจดหมายของ ' + saved.sender : 'กรอกข้อมูลผู้ส่งและบันทึกก่อนทดสอบ';
    };
    form.oninput = () => { result.textContent = ''; paint(); };
    provider.onchange = () => { password.value = ''; paint(); };
    form.onsubmit = async event => {
      event.preventDefault();
      if (busy || !form.reportValidity()) return;
      const body = { provider: provider.value, sender: sender.value, password: password.value, origin: origin.value.trim(), revision: saved.revision };
      busy = true; paint();
      await act(save, () => api(endpoint, { method: 'POST', body }), response => {
        saved = response; load(); result.textContent = 'บันทึกแล้ว ใช้กับการส่งเมลครั้งถัดไป';
      });
      busy = false; paint();
    };
    test.onclick = async () => {
      if (test.disabled) return;
      busy = true; paint(); result.textContent = 'กำลังส่งเมลทดสอบ…';
      const response = await act(test, () => api(endpoint + '/test', { method: 'POST', body: { revision: saved.revision } }));
      result.textContent = response ? response.message : 'ยังส่งเมลทดสอบไม่สำเร็จ';
      busy = false; paint();
    };
    load(); paint();
  });
})();
