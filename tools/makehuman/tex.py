"""Paints the realistic athlete skin texture and the cloth/hair mask in the MakeHuman UV layout.
Inputs: <sex>_mesh.json and <sex>_ao.png from build2.py, MPFB CC0 region masks. Outputs 1024² JPG + PNG."""
import json, sys, random, os
from PIL import Image, ImageDraw, ImageFilter, ImageChops
OUT = sys.argv[1]; RES = 1024
MASKS = os.path.join(os.environ.get("MPFB_SRC", "mpfb2/src"), "mpfb/data/textures/")
def region(name): return Image.open(MASKS + f"mpfb_{name}.jpg").convert("L").resize((RES, RES))

for sex in ["male", "female"]:
    d = json.load(open(f"{OUT}/{sex}_mesh.json"))
    B, V, dom = d["bones"], d["verts"], d["dom"]
    arms = {"upperarm_l", "upperarm_r", "lowerarm_l", "lowerarm_r", "hand_l", "hand_r"} | {k for k in B if k.startswith(("thumb", "index", "middle", "ring", "pinky"))}
    knee = B["calf_l"][2]; hip = B["thigh_l"][2]; pelvis = B["pelvis"][2]
    shorts_top = pelvis + 0.11
    shorts_bot = knee + 0.55 * (hip - knee)
    sp2 = B["spine_02"][2]; clav = B["clavicle_l"][2]
    head = B["Head"]; top = max(v[2] for v in V)
    eyes = d["eyes"]; eye_z = sum(p[2] for p in eyes) / len(eyes)
    front_y = min(v[1] for v, b in zip(V, dom) if b == "Head")

    def cls(vi):
        x, y, z = V[vi]; b = dom[vi]
        if b not in arms and shorts_bot <= z <= shorts_top: return "cloth"
        if sex == "female" and b not in arms and (sp2 + 0.03) <= z <= (clav - 0.07): return "cloth"
        if b == "Head":
            fwd = y - front_y                                        # 0 at the brow, grows toward the back
            if z > eye_z + 0.058 - min(fwd, 0.08) * 0.35: return "hair"  # hairline, lower at the temples
            if fwd > 0.085 and z > eye_z - 0.035 - (fwd - 0.085) * 0.9: return "hair"  # sides and back, down to the nape
        return "skin"

    mask = Image.new("RGB", (RES, RES), (0, 0, 0)); md = ImageDraw.Draw(mask)
    brow = Image.new("L", (RES, RES), 0); bd = ImageDraw.Draw(brow)
    for poly in d["polys"]:
        pts = [(u * RES, (1 - v) * RES) for u, v, _ in poly]
        cs = [cls(vi) for _, _, vi in poly]
        c = max(set(cs), key=cs.count)
        if c == "cloth": md.polygon(pts, fill=(255, 255, 255))
        elif c == "hair": md.polygon(pts, fill=(0, 255, 0))
        # Eyebrows: a band just above each eye, on the front of the face.
        vs = [V[vi] for _, _, vi in poly]
        cx = sum(p[0] for p in vs) / len(vs); cz = sum(p[2] for p in vs) / len(vs); cy = sum(p[1] for p in vs) / len(vs)
        ax = abs(cx)
        if 0.012 < ax < 0.058 and cy < front_y + 0.06:
            zc = eye_z + 0.022 + 0.008 * (1 - abs(ax - 0.035) / 0.023) - 0.006 * max(0, (ax - 0.045) / 0.013)
            if abs(cz - zc) < (0.0042 if sex == "female" else 0.0055): bd.polygon(pts, fill=255)
    # Smooth the jagged polygon edges, then close UV seams.
    chans = [c.filter(ImageFilter.GaussianBlur(4)).point(lambda x: 255 if x > 110 else 0) for c in mask.split()]
    # Ears are never hair.
    ears = region("ears").point(lambda e: 255 if e > 40 else 0).filter(ImageFilter.MaxFilter(9))
    chans[1] = ImageChops.subtract(chans[1], ImageChops.subtract(ears, chans[2]))
    mask = Image.merge("RGB", chans).filter(ImageFilter.MaxFilter(3))

    ao = Image.open(f"{OUT}/{sex}_ao.png").convert("L").resize((RES, RES))
    # Skin: warm mid tone shaded by AO (the app recolours it to the athlete's tone by luminance).
    base = Image.new("RGB", (RES, RES), (206, 160, 132))
    shade = ao.point(lambda a: int(255 * (0.55 + 0.45 * (a / 255) ** 0.8)))
    skin = ImageChops.multiply(base, Image.merge("RGB", [shade] * 3))
    # Fine pore/variation noise.
    random.seed(7)
    noise = Image.effect_noise((RES, RES), 18).filter(ImageFilter.GaussianBlur(0.8)).point(lambda n: int(235 + (n - 128) * 0.12))
    skin = ImageChops.multiply(skin, Image.merge("RGB", [noise] * 3))
    def tintin(img, m, rgb, a):
        layer = ImageChops.multiply(img, Image.new("RGB", (RES, RES), rgb))
        return Image.composite(layer, img, m.point(lambda x: int(x * a)))
    skin = tintin(skin, region("lips"), (225, 165, 160) if sex == "male" else (215, 135, 135), 0.75)
    skin = tintin(skin, region("eyelids"), (215, 175, 165), 0.6)
    skin = tintin(skin, region("ears"), (240, 200, 190), 0.35)
    skin = tintin(skin, region("fingernails"), (255, 215, 205), 0.6)
    skin = tintin(skin, region("toenails"), (255, 215, 205), 0.6)
    # Eyebrows: dark, soft-edged hair strokes.
    brow = brow.filter(ImageFilter.MinFilter(3)).filter(ImageFilter.GaussianBlur(1.4))
    strokes = Image.effect_noise((RES, RES), 25).filter(ImageFilter.GaussianBlur(0.4)).point(lambda n: max(0, min(255, int(215 + (n - 128) * 0.6))))
    brow = ImageChops.multiply(brow, strokes)
    skin = Image.composite(ImageChops.multiply(skin, Image.new("RGB", (RES, RES), (62, 48, 40))), skin, brow)
    # Hair areas: short-cropped hair texture (dark, with strand noise) — the app tints it with the hair colour.
    hairm = mask.split()[1].point(lambda g: 255 if g > 127 else 0)
    hairm = ImageChops.subtract(hairm, mask.split()[2].point(lambda b: 255 if b > 127 else 0))
    strand = Image.effect_noise((RES, RES), 70).filter(ImageFilter.GaussianBlur(0.6)).point(lambda n: int(70 + n * 0.35))
    hair_rgb = ImageChops.multiply(Image.merge("RGB", [strand] * 3), Image.merge("RGB", [shade] * 3))
    skin = Image.composite(hair_rgb, skin, hairm.filter(ImageFilter.GaussianBlur(5)))
    # Cloth: neutral grey fabric with AO; seams darker at the edges.
    clothm = mask.split()[2].point(lambda b: 255 if b > 127 else 0)
    fabric = ImageChops.multiply(Image.new("RGB", (RES, RES), (150, 150, 155)), Image.merge("RGB", [shade] * 3))
    edge = ImageChops.subtract(clothm, clothm.filter(ImageFilter.MinFilter(9)))
    fabric = ImageChops.multiply(fabric, Image.merge("RGB", [edge.filter(ImageFilter.GaussianBlur(2)).point(lambda e: 255 - e // 5)] * 3))
    skin = Image.composite(fabric, skin, clothm)
    skin.save(f"{OUT}/real_{sex}_skin.jpg", quality=90)
    mask.resize((512, 512), Image.NEAREST).save(f"{OUT}/real_{sex}_mask.png")
    print(sex, "done")
