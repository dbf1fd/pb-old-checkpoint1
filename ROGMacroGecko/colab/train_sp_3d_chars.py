# ShootingPoint 3D Character Model Renderer + YOLOv11n Trainer (FP32 TFLite)
# Run this single cell on Google Colab with GPU (T4) enabled.
import os, sys, math, random, shutil, urllib.request
os.environ["PYOPENGL_PLATFORM"] = "egl"

# 1. Install deps
os.system("pip -q install trimesh pyrender PyOpenGL Pillow ultralytics")

import numpy as np
from PIL import Image, ImageDraw
import trimesh
import pyrender
from ultralytics import YOLO

URLS = [
    "https://shootingpoint.xyz/assets/avatar/parts/F_S_DX_ACE-Blue/F_S_DX_ACE-Blue_LOD0.glb",
    "https://shootingpoint.xyz/assets/avatar/parts/F_S_BR_AfreecanBuffalo-Blue/F_S_BR_AfreecanBuffalo-Blue_LOD0.glb",
    "https://shootingpoint.xyz/assets/avatar/parts/M_S_AY_ASSC-Blue/M_S_AY_ASSC-Blue_LOD0.glb",
    "https://shootingpoint.xyz/assets/avatar/parts/M_S_BA_Badminton_ID-Blue/M_S_BA_Badminton_ID-Blue_LOD0.glb",
    "https://shootingpoint.xyz/assets/avatar/parts/M_S_BB_Badminton_TH-Blue/M_S_BB_Badminton_TH-Blue_LOD0.glb",
    "https://shootingpoint.xyz/assets/avatar/parts/M_S_AK_Basketball-Blue/M_S_AK_Basketball-Blue_LOD0.glb",
    "https://shootingpoint.xyz/assets/avatar/parts/F_S_CK_BatGirl-Blue/F_S_CK_BatGirl-Blue_LOD0.glb",
    "https://shootingpoint.xyz/assets/avatar/parts/M_S_BG_Berserker-Blue/M_S_BG_Berserker-Blue_LOD0.glb",
    "https://shootingpoint.xyz/assets/avatar/parts/F_S_DJ_Biker-Blue/F_S_DJ_Biker-Blue_LOD0.glb",
    "https://shootingpoint.xyz/assets/avatar/parts/M_S_AI_Boarder-Blue/M_S_AI_Boarder-Blue_LOD0.glb",
    "https://shootingpoint.xyz/assets/avatar/parts/F_S_DN_Bulletproof-Blue/F_S_DN_Bulletproof-Blue_LOD0.glb",
    "https://shootingpoint.xyz/assets/avatar/parts/F_S_AK_BunnyGirl-Blue/F_S_AK_BunnyGirl-Blue_LOD0.glb",
    "https://shootingpoint.xyz/assets/avatar/parts/F_S_DX_ACE-Red/F_S_DX_ACE-Red_LOD0.glb",
    "https://shootingpoint.xyz/assets/avatar/parts/F_S_BR_AfreecanBuffalo-Red/F_S_BR_AfreecanBuffalo-Red_LOD0.glb",
    "https://shootingpoint.xyz/assets/avatar/parts/M_S_AY_APB101-Red/M_S_AY_APB101-Red_LOD0.glb",
    "https://shootingpoint.xyz/assets/avatar/parts/M_S_BA_Badminton_ID-Red/M_S_BA_Badminton_ID-Red_LOD0.glb",
    "https://shootingpoint.xyz/assets/avatar/parts/M_S_BB_Badminton_TH-Red/M_S_BB_Badminton_TH-Red_LOD0.glb",
    "https://shootingpoint.xyz/assets/avatar/parts/M_S_AK_Basketball-Red/M_S_AK_Basketball-Red_LOD0.glb",
    "https://shootingpoint.xyz/assets/avatar/parts/F_S_CK_BatGirl-Red/F_S_CK_BatGirl-Red_LOD0.glb",
    "https://shootingpoint.xyz/assets/avatar/parts/M_S_BG_Berserker-Red/M_S_BG_Berserker-Red_LOD0.glb",
    "https://shootingpoint.xyz/assets/avatar/parts/F_S_DJ_Biker-Red/F_S_DJ_Biker-Red_LOD0.glb",
    "https://shootingpoint.xyz/assets/avatar/parts/F_S_DN_Bulletproof-Red/F_S_DN_Bulletproof-Red_LOD0.glb",
    "https://shootingpoint.xyz/assets/avatar/parts/F_S_AK_BunnyGirl-Red/F_S_AK_BunnyGirl-Red_LOD0.glb",
    "https://shootingpoint.xyz/assets/avatar/parts/F_S_BT_CamoCoat-Red/F_S_BT_CamoCoat-Red_LOD0.glb",
]

os.makedirs("/content/sp_glbs", exist_ok=True)
sprites = []
renderer = pyrender.OffscreenRenderer(256, 256)

def render_glb_angles(glb_path, angles=12):
    out = []
    tm = trimesh.load(glb_path, force="scene")
    bounds = tm.bounds
    center = (bounds[0] + bounds[1]) * 0.5
    ext = bounds[1] - bounds[0]
    radius = float(np.linalg.norm(ext)) * 0.55
    if radius <= 1e-4:
        return out
    for a in range(angles):
        yaw = (2.0 * math.pi * a) / angles
        scene = pyrender.Scene(bg_color=[0, 0, 0, 0], ambient_light=[0.55, 0.55, 0.55])
        for name, geom in tm.geometry.items():
            try:
                mesh = pyrender.Mesh.from_trimesh(geom, smooth=False)
                scene.add(mesh)
            except Exception:
                pass
        cam = pyrender.PerspectiveCamera(yfov=np.pi / 3.2)
        dist = radius * 2.1
        cx = center[0] + dist * math.sin(yaw)
        cz = center[2] + dist * math.cos(yaw)
        cy = center[1] + ext[1] * 0.05
        # Look-at matrix
        eye = np.array([cx, cy, cz])
        target = center
        up = np.array([0.0, 1.0, 0.0])
        z_axis = eye - target
        z_axis /= np.linalg.norm(z_axis) + 1e-8
        x_axis = np.cross(up, z_axis)
        x_axis /= np.linalg.norm(x_axis) + 1e-8
        y_axis = np.cross(z_axis, x_axis)
        pose = np.eye(4)
        pose[:3, 0], pose[:3, 1], pose[:3, 2], pose[:3, 3] = x_axis, y_axis, z_axis, eye
        scene.add(cam, pose=pose)
        light = pyrender.DirectionalLight(color=np.ones(3), intensity=2.5)
        scene.add(light, pose=pose)
        color, depth = renderer.render(scene, flags=pyrender.RenderFlags.RGBA)
        mask = depth > 0
        ys, xs = np.where(mask)
        if len(xs) < 40:
            continue
        x0, x1, y0, y1 = xs.min(), xs.max() + 1, ys.min(), ys.max() + 1
        rgba = np.zeros((y1 - y0, x1 - x0, 4), dtype=np.uint8)
        rgba[:, :, :3] = color[y0:y1, x0:x1, :3]
        rgba[:, :, 3] = (mask[y0:y1, x0:x1].astype(np.uint8) * 255)
        out.append(Image.fromarray(rgba, "RGBA"))
    return out

ok_models = 0
for idx, u in enumerate(URLS):
    dst = f"/content/sp_glbs/m_{idx}.glb"
    try:
        urllib.request.urlretrieve(u, dst)
        sp = render_glb_angles(dst, angles=12)
        if sp:
            sprites.extend(sp)
            ok_models += 1
    except Exception as e:
        print(f"Skip {idx}: {e}")

renderer.delete()
print(f"Rendered {ok_models}/{len(URLS)} models -> {len(sprites)} sprites")

# 2. Build YOLO dataset (1200 train + 200 val + hard-negative wall/poster backgrounds)
ds = "/content/sp_3d_ds"
if os.path.exists(ds):
    shutil.rmtree(ds)
for sp in ("train", "val"):
    os.makedirs(f"{ds}/images/{sp}", exist_ok=True)
    os.makedirs(f"{ds}/labels/{sp}", exist_ok=True)

def make_bg(size=320, add_poster=False):
    base = np.random.randint(35, 110, (1, 1, 3), dtype=np.uint8)
    noise = np.random.randint(-18, 18, (size, size, 3), dtype=np.int16)
    arr = np.clip(base.astype(np.int16) + noise, 0, 255).astype(np.uint8)
    img = Image.fromarray(arr, "RGB")
    dr = ImageDraw.Draw(img)
    for _ in range(random.randint(3, 8)):
        x0, y0 = random.randint(0, size - 40), random.randint(0, size - 40)
        x1, y1 = min(size, x0 + random.randint(25, 140)), min(size, y0 + random.randint(25, 140))
        c = tuple(random.randint(25, 130) for _ in range(3))
        dr.rectangle([x0, y0, x1, y1], fill=c)
    if add_poster:
        px0, py0 = random.randint(20, 120), random.randint(20, 120)
        px1, py1 = px0 + random.randint(80, 160), py0 + random.randint(60, 120)
        dr.rectangle([px0, py0, px1, py1], fill=(55, 50, 48), outline=(15, 15, 15), width=4)
    return img

def gen_split(split, n_pos, n_neg):
    idx = 0
    for _ in range(n_pos):
        bg = make_bg(320, add_poster=(random.random() < 0.25))
        labels = []
        for _ in range(random.randint(1, 3)):
            sp = random.choice(sprites)
            th = random.randint(45, 220)
            tw = max(16, int(sp.width * (th / max(1, sp.height))))
            sp_r = sp.resize((tw, th), Image.BILINEAR)
            x = random.randint(0, max(0, 320 - tw))
            y = random.randint(0, max(0, 320 - th))
            bg.paste(sp_r, (x, y), sp_r)
            # class 1: enemy_body
            bx, by, bw, bh = (x + tw / 2) / 320, (y + th / 2) / 320, tw / 320, th / 320
            labels.append(f"1 {bx:.6f} {by:.6f} {bw:.6f} {bh:.6f}")
            # class 0: enemy_head (top 20% of body)
            hh = th * 0.20
            hw = tw * 0.45
            hx, hy = (x + tw / 2) / 320, (y + hh / 2) / 320
            labels.append(f"0 {hx:.6f} {hy:.6f} {hw/320:.6f} {hh/320:.6f}")
        bg.save(f"{ds}/images/{split}/{idx:05d}.jpg", quality=88)
        with open(f"{ds}/labels/{split}/{idx:05d}.txt", "w") as f:
            f.write("\n".join(labels))
        idx += 1
    for _ in range(n_neg):
        bg = make_bg(320, add_poster=True)
        bg.save(f"{ds}/images/{split}/{idx:05d}.jpg", quality=88)
        open(f"{ds}/labels/{split}/{idx:05d}.txt", "w").close()
        idx += 1

gen_split("train", 1200, 250)
gen_split("val", 200, 50)

with open(f"{ds}/data.yaml", "w") as f:
    f.write(f"path: {ds}\ntrain: images/train\nval: images/val\nnames:\n  0: enemy_head\n  1: enemy_body\n")

# 3. Train YOLOv11n
model = YOLO("yolo11n.pt")
res = model.train(data=f"{ds}/data.yaml", epochs=35, imgsz=320, batch=32, device=0, name="sp_3d_v1")

# 4. Export FP32 TFLite & verify
best_pt = "/content/runs/detect/sp_3d_v1/weights/best.pt"
exported = YOLO(best_pt).export(format="tflite", imgsz=320, int8=False)
shutil.copy(exported, "/content/sp_3d_v1.tflite")

import tensorflow as tf
interp = tf.lite.Interpreter(model_path="/content/sp_3d_v1.tflite")
interp.allocate_tensors()
in_d, out_d = interp.get_input_details()[0], interp.get_output_details()[0]
im = np.array(Image.open(f"{ds}/images/val/00000.jpg").resize((320, 320)), dtype=np.float32) / 255.0
interp.set_tensor(in_d["index"], im[None, ...])
interp.invoke()
out = interp.get_tensor(out_d["index"])[0]  # [6, 2100]
scores = out[4:, :]
print("VERIFY OUT SHAPE:", out.shape, "MAX_CONF:", float(scores.max()), "BOXES>0.25:", int((scores.max(axis=0) > 0.25).sum()))

from google.colab import files
files.download("/content/sp_3d_v1.tflite")
