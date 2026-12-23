"""Paints the realistic athlete skin texture and the cloth/hair mask in the MakeHuman UV layout.
Inputs: <sex>_mesh.json and <sex>_ao.png from build2.py, MPFB CC0 region masks. Outputs 1024² JPG + PNG.
Regions are decided per pixel from the interpolated 3D position, so hems and the hairline are smooth."""
import json, sys, os
import numpy as np
from PIL import Image, ImageFilter
OUT = sys.argv[1]; RES = 1024
MASKS = os.path.join(os.environ.get("MPFB_SRC", "mpfb2/src"), "mpfb/data/textures/")
def region(name): return np.asarray(Image.open(MASKS + f"mpfb_{name}.jpg").convert("L").resize((RES, RES)), np.float32) / 255

def raster(d, attrs):
    """Interpolates per-vertex attributes (N×K) over the UV layout. Returns (RES,RES,K) and coverage."""
    out = np.zeros((RES, RES, attrs.shape[1]), np.float32); cov = np.zeros((RES, RES), bool)
    for poly in d["polys"]:
        for tri in ([poly[0], poly[i], poly[i + 1]] for i in range(1, len(poly) - 1)):
            P = np.array([[u * RES - 0.5, (1 - v) * RES - 0.5] for u, v, _ in tri], np.float32)
            A = attrs[[vi for _, _, vi in tri]]
            x0, y0 = np.floor(P.min(0)).astype(int).clip(0, RES - 1); x1, y1 = np.ceil(P.max(0)).astype(int).clip(0, RES - 1)
            xs, ys = np.meshgrid(np.arange(x0, x1 + 1), np.arange(y0, y1 + 1))
            (ax, ay), (bx, by), (cx, cy) = P
            den = (by - cy) * (ax - cx) + (cx - bx) * (ay - cy)
            if abs(den) < 1e-9: continue
            w0 = ((by - cy) * (xs - cx) + (cx - bx) * (ys - cy)) / den
            w1 = ((cy - ay) * (xs - cx) + (ax - cx) * (ys - cy)) / den
            w2 = 1 - w0 - w1
            m = (w0 >= -0.02) & (w1 >= -0.02) & (w2 >= -0.02)
            if not m.any(): continue
            val = w0[..., None] * A[0] + w1[..., None] * A[1] + w2[..., None] * A[2]
            out[ys[m], xs[m]] = val[m]; cov[ys[m], xs[m]] = True
    return out, cov

def pad(img, cov, steps=24):
    """Bleeds island colours into empty texels so mipmaps and seams never show the background."""
    img = img.copy(); c = cov.copy()
    for _ in range(steps):
        acc = np.zeros_like(img); n = np.zeros(c.shape, np.float32)
        for dy, dx in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            sh = np.roll(np.roll(img, dy, 0), dx, 1); sc = np.roll(np.roll(c, dy, 0), dx, 1)
            acc += sh * sc[..., None]; n += sc
        grow = (~c) & (n > 0)
        img[grow] = acc[grow] / n[grow][:, None]; c |= grow
    img[~c] = img[c].mean(0)
    return img

def smooth(x, r): return np.asarray(Image.fromarray((x.clip(0, 1) * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(r)), np.float32) / 255
def noise(seed, blur, scale=1.0):
    rng = np.random.default_rng(seed); n = rng.random((RES, RES)).astype(np.float32)
    return smooth(n, blur) * scale if blur else n * scale

for sex in ["male", "female"]:
    d = json.load(open(f"{OUT}/{sex}_mesh.json"))
    B, V, dom = d["bones"], np.array(d["verts"], np.float32), d["dom"]
    arms = {"upperarm_l", "upperarm_r", "lowerarm_l", "lowerarm_r", "hand_l", "hand_r"} | {k for k in B if k.startswith(("thumb", "index", "middle", "ring", "pinky"))}
    isarm = np.array([1.0 if b in arms else 0.0 for b in dom], np.float32)
    ishead = np.array([1.0 if b in ("Head",) else 0.0 for b in dom], np.float32)
    attrs = np.column_stack([V, isarm, ishead])
    A, cov = raster(d, attrs)
    x, y, z, arm, head = (A[..., i] for i in range(5))
    knee = B["calf_l"][2]; hip = B["thigh_l"][2]; pelvis = B["pelvis"][2]
    shorts_top = pelvis + 0.11; shorts_bot = knee + 0.55 * (hip - knee)
    sp2 = B["spine_02"][2]; clav = B["clavicle_l"][2]
    eyes = np.array(d["eyes"]); eye_z = eyes[:, 2].mean()
    front_y = V[np.array(dom) == "Head"][:, 1].min()
    body = (arm < 0.5) & cov
    cloth = body & (z >= shorts_bot) & (z <= shorts_top)
    if sex == "female": cloth |= body & (z >= sp2 + 0.03) & (z <= clav - 0.07)
    fwd = y - front_y
    hair = (head > 0.5) & cov & ((z > eye_z + 0.058 - np.minimum(fwd, 0.08) * 0.35) | ((fwd > 0.085) & (z > eye_z - 0.035 - (fwd - 0.085) * 0.9)))
    ears = smooth((region("ears") > 0.15).astype(np.float32), 3) > 0.2
    hair &= ~ears
    # Eyebrows: arched band above each eye on the front of the face.
    ax = np.abs(x)
    zc = eye_z + 0.022 + 0.008 * (1 - np.abs(ax - 0.035) / 0.023) - 0.006 * np.maximum(0, (ax - 0.045) / 0.013)
    half = (0.0042 if sex == "female" else 0.0055) * (1 - 0.5 * np.clip((ax - 0.04) / 0.018, 0, 1))
    brow = (head > 0.5) & cov & (ax > 0.012) & (ax < 0.058) & (fwd < 0.06) & (np.abs(z - zc) < half)
    brow = smooth(brow.astype(np.float32), 1.0) * 0.85

    ao = np.asarray(Image.open(f"{OUT}/{sex}_ao.png").convert("L").resize((RES, RES)), np.float32) / 255
    shade = 0.42 + 0.58 * ao ** 1.15                       # stronger muscle definition
    skin = np.array([206, 160, 132], np.float32) / 255 * shade[..., None]
    skin *= (0.94 + 0.08 * noise(1, 0.8))[..., None]       # pores / tone variation
    def tint(img, m, rgb, a): return img * (1 - m[..., None] * a) + img * (np.array(rgb, np.float32) / 255) * (m[..., None] * a)
    skin = tint(skin, region("lips"), (225, 165, 160) if sex == "male" else (215, 135, 135), 0.75)
    skin = tint(skin, region("eyelids"), (215, 175, 165), 0.6)
    skin = tint(skin, region("ears"), (240, 200, 190), 0.35)
    skin = tint(skin, region("fingernails"), (255, 215, 205), 0.6)
    skin = tint(skin, region("toenails"), (255, 215, 205), 0.6)
    strokes = (0.75 + 0.35 * noise(2, 0.4)).clip(0, 1)
    skin = tint(skin, brow * strokes, (62, 48, 40), 1.0)
    # Hair: short strands, soft hairline.
    hm = smooth(hair.astype(np.float32), 4)
    # Strands: fine noise stretched along one axis, plus darker roots near the hairline.
    st = np.asarray(Image.fromarray((noise(3, 0) * 255).astype(np.uint8)).resize((RES // 6, RES)).resize((RES, RES), Image.BILINEAR), np.float32) / 255
    strand = (0.2 + 0.22 * st + 0.06 * noise(4, 0.6)) * (0.55 + 0.45 * shade) * (0.8 + 0.2 * hm)
    skin = skin * (1 - hm[..., None]) + strand[..., None] * hm[..., None]
    # Cloth: neutral grey fabric, soft hem shading.
    cm = smooth(cloth.astype(np.float32), 1.2)
    hem = smooth(cloth.astype(np.float32), 5)
    fabric = (np.array([150, 150, 155], np.float32) / 255 * shade[..., None]) * (0.85 + 0.15 * hem)[..., None]
    skin = skin * (1 - cm[..., None]) + fabric * cm[..., None]
    skin = pad(skin, cov)
    Image.fromarray((skin.clip(0, 1) * 255).astype(np.uint8)).save(f"{OUT}/real_{sex}_skin.jpg", quality=90)
    # Mask: white = cloth, green = hair (blue channel = cloth for the app's cloth test). Padded like the texture.
    mk = np.zeros((RES, RES, 3), np.float32)
    mk[cloth] = 1.0; mk[hair & ~cloth] = (0, 1, 0)
    mk = pad(mk, cov, 12)
    Image.fromarray((mk.round() * 255).astype(np.uint8)).resize((512, 512), Image.NEAREST).save(f"{OUT}/real_{sex}_mask.png")
    # Hair shell thickness: a wide fade so the volume tapers off over ~1.5 cm at the hairline.
    np.save(f"{OUT}/{sex}_hair.npy", smooth(hair.astype(np.float32), 4) * smooth(smooth(hair.astype(np.float32), 4) > 0.97, 10))
    print(sex, "done")
