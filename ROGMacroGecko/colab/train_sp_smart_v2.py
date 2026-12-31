# ShootingPoint Smart AI Aimbot Trainer v2 (Real Map Backgrounds + 30 3D Chars + Frozen COCO Backbone)
import os, sys, math, random, shutil, subprocess, urllib.request

os.system("pip -q install trimesh pyrender PyOpenGL Pillow ultralytics")

MAP_URLS = ["https://shootingpoint.xyz/assets/pc3123/maps/a_blowcity/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/airport/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/ampera/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/angkorruins/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/ballistic/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/bankhall/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/battleship/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/biolab/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/blackmamba/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/blackpanther/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/blowcity/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/breakdown/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/breedingnest/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/brokenalley/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/burninghall/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/c_point/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/cargoport/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/cargoship/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/cemetery/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/construction/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/construction2/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/crackdown/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/d_breakdown/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/dsquad/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/d_uptown/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/desertcamp/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/desertcanyon/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/dinolab/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/dinoruins/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/downtown/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/downtown2/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/dragonalley/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/draintunnel/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/easternroad/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/f_uptown/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/facerock/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/fallucity/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/fatalzone/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/fishmarket/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/fortsantiago/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/ghosttown/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/glass_lab/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/glass_updown/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/grandbazaar/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/gustav/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/hardrock/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/hawkeye/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/helispot/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/hindrance/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/historic_site/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/holiday/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/holiday2/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/hospital/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/hotelcamouflage/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/housemuseum/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/infection_airport/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/junkyard/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/khaosarn/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/kickpoint/thumbnail.png","https://shootingpoint.xyz/assets/pc3123/maps/library/thumbnail.png"]
CHAR_URLS = ["https://shootingpoint.xyz/assets/avatar/parts/F_S_DX_ACE-Blue/F_S_DX_ACE-Blue_LOD0.glb","https://shootingpoint.xyz/assets/avatar/parts/F_S_BR_AfreecanBuffalo-Blue/F_S_BR_AfreecanBuffalo-Blue_LOD0.glb","https://shootingpoint.xyz/assets/avatar/parts/M_S_AY_ASSC-Blue/M_S_AY_ASSC-Blue_LOD0.glb","https://shootingpoint.xyz/assets/avatar/parts/M_S_BA_Badminton_ID-Blue/M_S_BA_Badminton_ID-Blue_LOD0.glb","https://shootingpoint.xyz/assets/avatar/parts/M_S_BB_Badminton_TH-Blue/M_S_BB_Badminton_TH-Blue_LOD0.glb","https://shootingpoint.xyz/assets/avatar/parts/M_S_AK_Basketball-Blue/M_S_AK_Basketball-Blue_LOD0.glb","https://shootingpoint.xyz/assets/avatar/parts/F_S_CK_BatGirl-Blue/F_S_CK_BatGirl-Blue_LOD0.glb","https://shootingpoint.xyz/assets/avatar/parts/M_S_BG_Berserker-Blue/M_S_BG_Berserker-Blue_LOD0.glb","https://shootingpoint.xyz/assets/avatar/parts/F_S_DJ_Biker-Blue/F_S_DJ_Biker-Blue_LOD0.glb","https://shootingpoint.xyz/assets/avatar/parts/M_S_AI_Boarder-Blue/M_S_AI_Boarder-Blue_LOD0.glb","https://shootingpoint.xyz/assets/avatar/parts/F_S_DN_Bulletproof-Blue/F_S_DN_Bulletproof-Blue_LOD0.glb","https://shootingpoint.xyz/assets/avatar/parts/F_S_AK_BunnyGirl-Blue/F_S_AK_BunnyGirl-Blue_LOD0.glb","https://shootingpoint.xyz/assets/avatar/parts/F_S_BT_CamoCoat-Blue/F_S_BT_CamoCoat-Blue_LOD0.glb","https://shootingpoint.xyz/assets/avatar/parts/M_S_BD_Camouflage-Blue/M_S_BD_Camouflage-Blue_LOD0.glb","https://shootingpoint.xyz/assets/avatar/parts/F_S_CW_CatDoll-Blue/F_S_CW_CatDoll-Blue_LOD0.glb","https://shootingpoint.xyz/assets/avatar/parts/F_S_DX_ACE-Red/F_S_DX_ACE-Red_LOD0.glb","https://shootingpoint.xyz/assets/avatar/parts/F_S_BR_AfreecanBuffalo-Red/F_S_BR_AfreecanBuffalo-Red_LOD0.glb","https://shootingpoint.xyz/assets/avatar/parts/M_S_AY_APB101-Red/M_S_AY_APB101-Red_LOD0.glb","https://shootingpoint.xyz/assets/avatar/parts/M_S_BA_Badminton_ID-Red/M_S_BA_Badminton_ID-Red_LOD0.glb","https://shootingpoint.xyz/assets/avatar/parts/M_S_BB_Badminton_TH-Red/M_S_BB_Badminton_TH-Red_LOD0.glb","https://shootingpoint.xyz/assets/avatar/parts/M_S_AK_Basketball-Red/M_S_AK_Basketball-Red_LOD0.glb","https://shootingpoint.xyz/assets/avatar/parts/F_S_CK_BatGirl-Red/F_S_CK_BatGirl-Red_LOD0.glb","https://shootingpoint.xyz/assets/avatar/parts/M_S_BG_Berserker-Red/M_S_BG_Berserker-Red_LOD0.glb","https://shootingpoint.xyz/assets/avatar/parts/F_S_DJ_Biker-Red/F_S_DJ_Biker-Red_LOD0.glb","https://shootingpoint.xyz/assets/avatar/parts/F_S_DN_Bulletproof-Red/F_S_DN_Bulletproof-Red_LOD0.glb","https://shootingpoint.xyz/assets/avatar/parts/F_S_AK_BunnyGirl-Red/F_S_AK_BunnyGirl-Red_LOD0.glb","https://shootingpoint.xyz/assets/avatar/parts/F_S_BT_CamoCoat-Red/F_S_BT_CamoCoat-Red_LOD0.glb","https://shootingpoint.xyz/assets/avatar/parts/M_S_BD_Camouflage-Red/M_S_BD_Camouflage-Red_LOD0.glb","https://shootingpoint.xyz/assets/avatar/parts/F_S_CW_CatDoll-Red/F_S_CW_CatDoll-Red_LOD0.glb","https://shootingpoint.xyz/assets/avatar/parts/M_S_AD_Chemical-Red/M_S_AD_Chemical-Red_LOD0.glb"]

HDR = {
    "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/125.0 Safari/537.36",
    "Referer": "https://shootingpoint.xyz/",
}

def dl(url, dst):
    req = urllib.request.Request(url, headers=HDR)
    with urllib.request.urlopen(req, timeout=20) as r, open(dst, "wb") as f:
        f.write(r.read())

os.makedirs("/content/sp_v2_maps", exist_ok=True)
os.makedirs("/content/sp_v2_glbs", exist_ok=True)
os.makedirs("/content/sp_v2_sprites", exist_ok=True)

ok_maps = []
for i, u in enumerate(MAP_URLS):
    dst = f"/content/sp_v2_maps/map_{i:03d}.png"
    try:
        if not os.path.exists(dst):
            dl(u, dst)
        ok_maps.append(dst)
    except Exception:
        pass
print(f"Downloaded {len(ok_maps)}/{len(MAP_URLS)} real map backgrounds")

ok_glbs = []
for i, u in enumerate(CHAR_URLS):
    dst = f"/content/sp_v2_glbs/char_{i:03d}.glb"
    try:
        if not os.path.exists(dst):
            dl(u, dst)
        ok_glbs.append(dst)
    except Exception:
        pass
print(f"Downloaded {len(ok_glbs)}/{len(CHAR_URLS)} 3D character GLBs")

render_code = """
import os, math, glob, numpy as np
os.environ['PYOPENGL_PLATFORM'] = 'egl'
from PIL import Image
import trimesh, pyrender

renderer = pyrender.OffscreenRenderer(256, 256)
idx = 0
for p in sorted(glob.glob('/content/sp_v2_glbs/*.glb')):
    try:
        tm = trimesh.load(p, force='scene')
        b = tm.bounds
        center = (b[0] + b[1]) * 0.5
        ext = b[1] - b[0]
        rad = float(np.linalg.norm(ext)) * 0.55
        if rad <= 1e-4:
            continue
        for a in range(12):
            yaw = (2.0 * math.pi * a) / 12.0
            scene = pyrender.Scene(bg_color=[0, 0, 0, 0], ambient_light=[0.55, 0.55, 0.55])
            for _, g in tm.geometry.items():
                try:
                    scene.add(pyrender.Mesh.from_trimesh(g, smooth=False))
                except Exception:
                    pass
            cam = pyrender.PerspectiveCamera(yfov=np.pi / 3.2)
            dist = rad * 2.1
            eye = np.array([center[0] + dist * math.sin(yaw), center[1] + ext[1] * 0.05, center[2] + dist * math.cos(yaw)])
            z = eye - center
            z /= np.linalg.norm(z) + 1e-8
            x = np.cross(np.array([0.0, 1.0, 0.0]), z)
            x /= np.linalg.norm(x) + 1e-8
            y = np.cross(z, x)
            pose = np.eye(4)
            pose[:3, 0], pose[:3, 1], pose[:3, 2], pose[:3, 3] = x, y, z, eye
            scene.add(cam, pose=pose)
            scene.add(pyrender.DirectionalLight(color=np.ones(3), intensity=2.4), pose=pose)
            color, depth = renderer.render(scene, flags=pyrender.RenderFlags.RGBA)
            mask = depth > 0
            ys, xs = np.where(mask)
            if len(xs) < 40:
                continue
            x0, x1, y0, y1 = xs.min(), xs.max() + 1, ys.min(), ys.max() + 1
            rgba = np.zeros((y1 - y0, x1 - x0, 4), dtype=np.uint8)
            rgba[:, :, :3] = color[y0:y1, x0:x1, :3]
            rgba[:, :, 3] = mask[y0:y1, x0:x1].astype(np.uint8) * 255
            Image.fromarray(rgba, 'RGBA').save(f'/content/sp_v2_sprites/sp_{idx:04d}.png')
            idx += 1
    except Exception:
        pass
renderer.delete()
print('RENDERED_SPRITES:', idx)
"""
with open("/content/render_v2.py", "w") as f:
    f.write(render_code)
subprocess.run([sys.executable, "/content/render_v2.py"], check=True)

import glob, numpy as np
from PIL import Image, ImageEnhance, ImageFilter, ImageDraw
from ultralytics import YOLO

sprite_paths = sorted(glob.glob("/content/sp_v2_sprites/*.png"))
sprites = [Image.open(p).convert("RGBA") for p in sprite_paths]
bg_imgs = [Image.open(p).convert("RGB") for p in ok_maps]
print(f"Loaded {len(sprites)} sprites and {len(bg_imgs)} real map backgrounds")

ds = "/content/sp_smart_v2"
if os.path.exists(ds):
    shutil.rmtree(ds)
for sp in ("train", "val"):
    os.makedirs(f"{ds}/images/{sp}", exist_ok=True)
    os.makedirs(f"{ds}/labels/{sp}", exist_ok=True)

def sample_real_bg():
    im = random.choice(bg_imgs)
    w, h = im.size
    side = random.randint(min(w, h) // 2, min(w, h))
    x0 = random.randint(0, max(0, w - side))
    y0 = random.randint(0, max(0, h - side))
    crop = im.crop((x0, y0, x0 + side, y0 + side)).resize((320, 320), Image.BILINEAR)
    if random.random() < 0.5:
        crop = crop.transpose(Image.FLIP_LEFT_RIGHT)
    crop = ImageEnhance.Brightness(crop).enhance(random.uniform(0.65, 1.25))
    return crop

def gen_split(split, n_pos, n_neg):
    idx = 0
    for _ in range(n_pos):
        bg = sample_real_bg()
        labels = []
        for _ in range(random.randint(1, 3)):
            sp = random.choice(sprites)
            th = random.randint(42, 230)
            tw = max(14, int(sp.width * (th / max(1, sp.height))))
            sp_r = sp.resize((tw, th), Image.BILINEAR)
            if random.random() < 0.5:
                sp_r = sp_r.transpose(Image.FLIP_LEFT_RIGHT)
            rgb = ImageEnhance.Brightness(sp_r.convert("RGB")).enhance(random.uniform(0.7, 1.2))
            if random.random() < 0.3:
                rgb = rgb.filter(ImageFilter.GaussianBlur(radius=0.6))
            sp_r = Image.merge("RGBA", (*rgb.split(), sp_r.split()[3]))
            x = random.randint(0, max(0, 320 - tw))
            y = random.randint(0, max(0, 320 - th))
            bg.paste(sp_r, (x, y), sp_r)
            bx, by, bw, bh = (x + tw / 2) / 320, (y + th / 2) / 320, tw / 320, th / 320
            labels.append(f"1 {bx:.6f} {by:.6f} {bw:.6f} {bh:.6f}")
            hh = th * 0.20
            hw = tw * 0.45
            hx, hy = (x + tw / 2) / 320, (y + hh / 2) / 320
            labels.append(f"0 {hx:.6f} {hy:.6f} {hw/320:.6f} {hh/320:.6f}")
        bg.save(f"{ds}/images/{split}/{idx:05d}.jpg", quality=90)
        with open(f"{ds}/labels/{split}/{idx:05d}.txt", "w") as f:
            f.write("\n".join(labels))
        idx += 1
    for _ in range(n_neg):
        bg = sample_real_bg()
        if random.random() < 0.4:
            dr = ImageDraw.Draw(bg)
            for _ in range(random.randint(2, 6)):
                rx0, ry0 = random.randint(0, 240), random.randint(0, 260)
                dr.rectangle([rx0, ry0, rx0 + random.randint(40, 120), ry0 + random.randint(12, 40)], fill=(25, 28, 36), outline=(120, 130, 150))
        bg.save(f"{ds}/images/{split}/{idx:05d}.jpg", quality=90)
        open(f"{ds}/labels/{split}/{idx:05d}.txt", "w").close()
        idx += 1

gen_split("train", 1600, 400)
gen_split("val", 240, 60)

with open(f"{ds}/data.yaml", "w") as f:
    f.write(f"path: {ds}\ntrain: images/train\nval: images/val\nnames:\n  0: enemy_head\n  1: enemy_body\n")

model = YOLO("yolo11n.pt")
res = model.train(
    data=f"{ds}/data.yaml", epochs=40, imgsz=320, batch=32, device=0,
    freeze=10, cos_lr=True, lr0=0.002, lrf=0.01,
    hsv_h=0.015, hsv_s=0.5, hsv_v=0.4, mosaic=0.8, mixup=0.1,
    name="sp_smart_v2",
)

best_pt = "/content/runs/detect/sp_smart_v2/weights/best.pt"
exported = YOLO(best_pt).export(format="tflite", imgsz=320, int8=False)
shutil.copy(exported, "/content/sp_smart_v2.tflite")

import tensorflow as tf
interp = tf.lite.Interpreter(model_path="/content/sp_smart_v2.tflite")
interp.allocate_tensors()
in_d, out_d = interp.get_input_details()[0], interp.get_output_details()[0]
is_nchw = (len(in_d["shape"]) == 4 and in_d["shape"][1] == 3)

def check_img(path):
    im = np.array(Image.open(path).resize((320, 320)), dtype=np.float32) / 255.0
    x = np.transpose(im, (2, 0, 1))[None, ...] if is_nchw else im[None, ...]
    interp.set_tensor(in_d["index"], x)
    interp.invoke()
    out = interp.get_tensor(out_d["index"])[0]
    sc = out[4:, :]
    return float(sc.max()), int((sc.max(axis=0) > 0.30).sum())

pos_max, pos_n = check_img(f"{ds}/images/val/00000.jpg")
neg_max, neg_n = check_img(f"{ds}/images/val/00250.jpg")
print(f"IN_SHAPE: {in_d['shape']} OUT_SHAPE: {out_d['shape']}")
print(f"POS_VERIFY: max={pos_max:.4f} boxes={pos_n} | NEG_VERIFY: max={neg_max:.4f} boxes={neg_n}")

from google.colab import files
files.download("/content/sp_smart_v2.tflite")
