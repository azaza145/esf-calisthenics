"""python flat.py <scratch folder>: the two flat maps of the muscles, front and back, for cards and for phones without 3D.
Red: how light the point is. Green: number of the muscle in muscles.bin (255: bone and tendon). Blue: how much of the body
is in the point. Drawn with the shader of the app in a browser (preview/shot.js)."""
import json, subprocess, sys
import numpy as np
from PIL import Image
OUT = sys.argv[1]
W, H, BIG = 380, 760, 4
grey = {"opt": {"bg": [0, 0, 0, 0]}}
jobs = []
for name, yaw in (("front", 0), ("back", 180)):
    view = [W * BIG, H * BIG, yaw, 2, 3.45, "0,0.825,0"]
    jobs += [[f"{OUT}/{name}_light.png", *view, grey], [f"{OUT}/{name}_number.png", *view, {"opt": {"numbers": True, "bg": [0, 0, 0, 0]}}]]
subprocess.run(["node", "preview/shot.js", "-", "?plain"], input=json.dumps(jobs), text=True, check=True)
for name in ("front", "back"):
    light = np.asarray(Image.open(f"{OUT}/{name}_light.png").convert("RGBA")).astype(float)
    number = np.asarray(Image.open(f"{OUT}/{name}_number.png").convert("RGBA"))
    on = light[..., 3] > 127
    luma = light[..., :3] @ (0.35, 0.45, 0.2)
    bone = number[..., 0] == 255
    # Flesh is darker than bone: both to the same scale, so that any colour can be laid over them.
    luma = np.where(bone, luma * 0.80, luma * 1.75).clip(0, 255) * on
    small = lambda x: x.reshape(H, BIG, W, BIG).mean((1, 3))
    cover = small(on.astype(float))
    middle = number[BIG // 2::BIG, BIG // 2::BIG, 0].copy()
    # At the edge the middle can be outside the body: take any point of the square that is not.
    blocks = np.where(on, number[..., 0].astype(int), -1).reshape(H, BIG, W, BIG).transpose(0, 2, 1, 3).reshape(H, W, -1).max(-1)
    middle = np.where(on[BIG // 2::BIG, BIG // 2::BIG], middle, blocks.clip(0))
    out = np.stack([small(luma) / np.maximum(cover, 1e-3), middle, cover * 255], -1).clip(0, 255).round().astype(np.uint8)
    out[cover == 0] = 0
    Image.fromarray(out).save(f"../../core/avatar3d/src/main/assets/anatomy/{name}.png", optimize=True)
    print(name, len(np.unique(middle[cover > 0])), "parts")
