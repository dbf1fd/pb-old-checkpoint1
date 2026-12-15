# Pb — สมัครบัญชีใหม่ไม่ได้ (IP + device ban)
## Root cause
`pbweb.mac` = pseudo-MAC สุ่มจาก crypto.getRandomValues(6) (o[0]=o[0]&254|2),
persist ใน localStorage + cookie `pbweb_bid`. ไม่ใช่ canvas/UA hash.
Proton เปลี่ยนแค่ IP, ไม่ได้ reset ค่านี้ + exit node เป็น VPN ASN ที่ blacklist ทั้งช่วง.
2 กับดักคู่กัน = ยังขึ้น "เครือข่ายนี้แบนหลายบัญชี".

## Reset device-id (run ใน console หน้าเกม / ผ่าน CDP)
```js
['pbweb.mac','pbweb.mt','pb.admission.client','pb.session.resume','pb.lastRoom.v1','pb.blackbox.v1','pb.assetBucket','pb.cq.v1']
  .forEach(k=>localStorage.removeItem(k));
['pbweb_bid','pbweb_mt'].forEach(c=>{
  document.cookie=c+'=; Max-Age=0; path=/; domain=.shootingpoint.xyz';
  document.cookie=c+'=; Max-Age=0; path=/';
});
location.reload();  // mac/cookiebid จะสุ่มใหม่ = device ใหม่
```

## สูตรสมัครใหม่ (ครบ 4)
1. IP = hotspot 4G/5G หรือ residential proxy (ไม่ใช่ VPN/datacenter)
2. โปรไฟล์ Brave ใหม่ (กัน state re-link)
3. reset device-id ตามสคริปต์ + reload
4. สมัคร

## Finger fields อื่นที่ส่ง server (ไม่ใช่ตัวแบนหลัก)
navigator.connection (rtt,downlink,net), navigator.deviceMemory, heapMB — metric เบา

## Caveat
server-side gate อื่น (country/linked email) มองไม่เห็นจาก client — ถ้ายังติด
ให้ดัก admission request ดู block code.
