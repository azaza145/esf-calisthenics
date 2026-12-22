"""Repack a Quaternius glTF (+.bin +png) into a compact GLB for Android.

- keeps only POSITION, NORMAL, TEXCOORD_0, JOINTS_0, WEIGHTS_0 (+ indices, skin matrices)
- resizes textures and re-encodes them (JPEG for colour/normal/roughness)
- fixes texture file names that the pack references but does not ship
Usage: python packglb.py <in.gltf> <out.glb> <textureDir> <size> [normalDir]
"""
import io
import json
import os
import struct
import sys

from PIL import Image

KEEP = {"POSITION", "NORMAL", "TEXCOORD_0", "JOINTS_0", "WEIGHTS_0"}
COMP = {5120: 1, 5121: 1, 5122: 2, 5123: 2, 5125: 4, 5126: 4}
NCOMP = {"SCALAR": 1, "VEC2": 2, "VEC3": 3, "VEC4": 4, "MAT4": 16}


def main():
    src, out, texdir, size = sys.argv[1], sys.argv[2], sys.argv[3], int(sys.argv[4])
    normdir = sys.argv[5] if len(sys.argv) > 5 else texdir
    g = json.load(open(src, encoding="utf-8"))
    base = os.path.dirname(src)
    bins = [open(os.path.join(base, b["uri"]), "rb").read() for b in g["buffers"]]

    def raw(acc_i):
        a = g["accessors"][acc_i]
        bv = g["bufferViews"][a["bufferView"]]
        n = a["count"]
        esz = COMP[a["componentType"]] * NCOMP[a["type"]]
        stride = bv.get("byteStride", esz)
        start = bv.get("byteOffset", 0) + a.get("byteOffset", 0)
        data = bins[bv["buffer"]]
        if stride == esz:
            return data[start:start + n * esz]
        return b"".join(data[start + i * stride:start + i * stride + esz] for i in range(n))

    out_bin = bytearray()
    views, accessors = [], []

    def add_view(blob, target=None):
        while len(out_bin) % 4:
            out_bin.append(0)
        v = {"buffer": 0, "byteOffset": len(out_bin), "byteLength": len(blob)}
        if target:
            v["target"] = target
        out_bin.extend(blob)
        views.append(v)
        return len(views) - 1

    remap = {}

    def copy_acc(i, target=None):
        if i in remap:
            return remap[i]
        a = dict(g["accessors"][i])
        a.pop("byteOffset", None)
        a["bufferView"] = add_view(raw(i), target)
        accessors.append(a)
        remap[i] = len(accessors) - 1
        return remap[i]

    for m in g["meshes"]:
        for p in m["primitives"]:
            p["attributes"] = {k: copy_acc(v, 34962) for k, v in p["attributes"].items() if k in KEEP}
            if "indices" in p:
                p["indices"] = copy_acc(p["indices"], 34963)
            p.pop("targets", None)
    for s in g.get("skins", []):
        if "inverseBindMatrices" in s:
            s["inverseBindMatrices"] = copy_acc(s["inverseBindMatrices"])

    # textures
    for img in g.get("images", []):
        uri = img.pop("uri")
        name = uri.replace("_png.png", ".png")
        is_normal = "Normal" in name
        path = os.path.join(normdir if is_normal else texdir, name)
        if not os.path.exists(path):
            path = os.path.join(texdir, name)
        im = Image.open(path).convert("RGB")
        s = size // 2 if "Roughness" in name or "Eye" in name else size
        im = im.resize((s, s), Image.LANCZOS)
        buf = io.BytesIO()
        im.save(buf, "JPEG", quality=88 if is_normal else 85, optimize=True)
        img["bufferView"] = add_view(buf.getvalue())
        img["mimeType"] = "image/jpeg"

    g["bufferViews"] = views
    g["accessors"] = accessors
    g["buffers"] = [{"byteLength": len(out_bin)}]
    g.setdefault("asset", {})["generator"] = "ESF packglb (from Quaternius CC0)"
    js = json.dumps(g, separators=(",", ":")).encode()
    js += b" " * ((4 - len(js) % 4) % 4)
    while len(out_bin) % 4:
        out_bin.append(0)
    total = 12 + 8 + len(js) + 8 + len(out_bin)
    with open(out, "wb") as f:
        f.write(struct.pack("<III", 0x46546C67, 2, total))
        f.write(struct.pack("<II", len(js), 0x4E4F534A) + js)
        f.write(struct.pack("<II", len(out_bin), 0x004E4942) + bytes(out_bin))
    print(out, os.path.getsize(out) // 1024, "KB")


if __name__ == "__main__":
    main()
