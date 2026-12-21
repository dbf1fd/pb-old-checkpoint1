'use strict';
// [RECRIADO] Owner-approved announcement artwork, selection and self-service image uploads.
(() => {
  const G = window.GM, base = new URL('.', document.currentScript.src);
  const imageUrl = id => new URL('announcement-badges/' + encodeURIComponent(id) + '.png', base).href;
  async function prepareImage(file) {
    if (!['image/png','image/jpeg','image/webp'].includes(file.type)) throw new Error('กรุณาเลือกไฟล์ PNG, JPG หรือ WebP');
    if (file.size > 10 * 1024 * 1024) throw new Error('รูปใหญ่เกินไป กรุณาเลือกรูปที่เล็กกว่า 10 MB');
    const data = await new Promise((resolve,reject) => { const r=new FileReader();r.onload=()=>resolve(r.result);r.onerror=()=>reject(new Error('อ่านไฟล์รูปไม่สำเร็จ'));r.readAsDataURL(file); });
    const image = new Image(); image.src = data; await image.decode();
    if (image.naturalWidth * image.naturalHeight > 16000000) throw new Error('ความละเอียดรูปสูงเกินไป กรุณาย่อรูปก่อน');
    const scale = Math.min(1,2048/image.naturalWidth,512/image.naturalHeight), canvas=document.createElement('canvas');
    canvas.width=Math.max(1,Math.round(image.naturalWidth*scale));canvas.height=Math.max(1,Math.round(image.naturalHeight*scale));
    const ctx=canvas.getContext('2d');ctx.drawImage(image,0,0,canvas.width,canvas.height);
    const pixels=ctx.getImageData(0,0,canvas.width,canvas.height).data;
    let left=canvas.width,top=canvas.height,right=-1,bottom=-1;
    for(let y=0;y<canvas.height;y++)for(let x=0;x<canvas.width;x++)if(pixels[(y*canvas.width+x)*4+3]>8){left=Math.min(left,x);top=Math.min(top,y);right=Math.max(right,x);bottom=Math.max(bottom,y);}
    if(right<left)throw new Error('ภาพนี้โปร่งใสทั้งหมด กรุณาเลือกรูปอื่น');
    const width=right-left+1,height=bottom-top+1,fit=Math.min(1,1024/width,256/height),output=document.createElement('canvas');
    output.width=Math.max(1,Math.round(width*fit));output.height=Math.max(1,Math.round(height*fit));
    output.getContext('2d').drawImage(canvas,left,top,width,height,0,0,output.width,output.height);
    return output.toDataURL('image/png');
  }
  G.installAnnouncementBadges = async root => {
    const {esc,api,act,toast}=G;
    let catalog=await api('/api/announcement-badges');
    root.innerHTML=`<div class="field"><span>ภาพหัวประกาศ</span><div class="ann-badge-grid" id="annBadgeGrid" role="group" aria-label="เลือกภาพหัวประกาศ"></div></div>
      <div class="ann-badge-upload"><input id="annBadgeName" maxlength="40" placeholder="ชื่อภาพของคุณ (ไม่ใส่ก็ได้)" aria-label="ชื่อภาพหัวประกาศ"><button type="button" class="btn" id="annBadgeAdd">เพิ่มภาพ</button><input id="annBadgeFile" type="file" accept="image/png,image/jpeg,image/webp" hidden></div>
      <p class="hint">เพิ่มภาพ PNG, JPG หรือ WebP ได้ แนะนำภาพแนวนอนพื้นหลังโปร่งใส</p>
      <div class="ann-badge-preview" aria-label="ตัวอย่างประกาศ"><span class="ann-badge-crop"><img id="annBadgePreviewImage" alt="ANNOUNCE"></span><span id="annBadgePreviewText"></span></div>`;
    const grid=root.querySelector('#annBadgeGrid'),preview=root.querySelector('#annBadgePreviewImage'),fileInput=root.querySelector('#annBadgeFile'),message=document.querySelector('#ann');
    function render() {
      document.dispatchEvent(new Event('announcement-badges-changed'));
      grid.innerHTML=catalog.options.map(option=>`<div class="ann-badge-tile"><button type="button" class="ann-badge-choice" data-badge="${esc(option.id)}" aria-pressed="${option.id===catalog.selectedId}"><img src="${esc(imageUrl(option.id))}" alt="${esc(option.name)}"><span>${esc(option.name)}</span></button>${option.builtIn?'':`<button type="button" class="btn sm bad ann-badge-delete" data-delete="${esc(option.id)}" aria-label="ลบภาพ ${esc(option.name)}">ลบ</button>`}</div>`).join('');
      const chosen=catalog.options.find(o=>o.id===catalog.selectedId);preview.src=imageUrl(chosen.id);preview.parentElement.classList.toggle('builtin',chosen.builtIn);
    }
    const updateText=()=>{root.querySelector('#annBadgePreviewText').textContent=message.value.trim()||'ข้อความประกาศจะแสดงตรงนี้';};
    message.addEventListener('input',updateText);updateText();render();
    grid.onclick=async e=>{
      const remove=e.target.closest('[data-delete]');
      if(remove){
        const chosen=catalog.options.find(o=>o.id===remove.dataset.delete);
        if(chosen&&await G.modal({title:'ลบภาพหัวประกาศนี้?',text:chosen.name,ok:'ลบภาพ',danger:true}))
          await act(remove,()=>api('/api/announcement-badges/'+encodeURIComponent(chosen.id),{method:'DELETE'}),result=>{catalog=result;render();});
        return;
      }
      const button=e.target.closest('[data-badge]');if(!button||button.dataset.badge===catalog.selectedId)return;
      await act(button,()=>api('/api/announcement-badges/select',{method:'POST',body:{id:button.dataset.badge}}),result=>{catalog=result;render();});
    };
    root.querySelector('#annBadgeAdd').onclick=()=>fileInput.click();
    fileInput.onchange=async()=>{
      const file=fileInput.files[0];if(!file)return;
      const add=root.querySelector('#annBadgeAdd');add.disabled=true;
      try{
        const image=await prepareImage(file),name=root.querySelector('#annBadgeName').value.trim()||file.name.replace(/\.[^.]+$/,'');
        await act(add,()=>api('/api/announcement-badges',{method:'POST',body:{name,image}}),result=>{catalog=result;render();root.querySelector('#annBadgeName').value='';});
      }catch(error){toast(error.message,true);}finally{add.disabled=false;fileInput.value='';}
    };
    return {selectedId:()=>catalog.selectedId};
  };
})();
