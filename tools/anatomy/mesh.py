"""Step 1: python mesh.py <BodyParts3D_data> <out>
Reads the pieces of BodyParts3D, welds and lightens them, and writes one mesh per muscle (both sides together), the bones,
the tendons and the eyes to <out>/meshes.npz. Metres, feet on y = 0, front = +z, the person's left = +x."""
import os, re, sys
from concurrent.futures import ProcessPoolExecutor
import numpy as np
import fast_simplification
from parts import BONES, EYES, MUSCLES, NOT_BONES, TENDONS

SRC, OUT = sys.argv[1], sys.argv[2]
# Triangles for each square centimetre of surface, the least and the most for one piece.
DENSITY = {"muscle": (2.6, 90, 3600), "bone": (0.9, 40, 1500), "tendon": (1.6, 80, 1600), "eye": (60, 1200, 2400)}


def names():
    out = {}
    for line in open(SRC + "/parts_list_e.txt", encoding="utf-8", errors="replace"):
        p = line.rstrip("\n").split("\t")
        if len(p) > 1 and os.path.exists(f"{SRC}/stl/{p[0]}.stl"):
            out[p[1].strip()] = p[0]
    return out


def load(fid):
    raw = np.fromfile(f"{SRC}/stl/{fid}.stl", dtype=np.uint8)[84:]
    tri = raw[: len(raw) // 50 * 50].reshape(-1, 50)[:, 12:48].copy().view("<f4").reshape(-1, 3).astype(np.float64)
    v, inv = np.unique(np.round(tri, 3), axis=0, return_inverse=True)
    f = inv.reshape(-1, 3)
    f = f[(f[:, 0] != f[:, 1]) & (f[:, 1] != f[:, 2]) & (f[:, 0] != f[:, 2])]
    return v, f


def area(v, f):
    return np.linalg.norm(np.cross(v[f[:, 1]] - v[f[:, 0]], v[f[:, 2]] - v[f[:, 0]]), axis=1).sum() / 2


def light(job):
    fid, kind = job
    v, f = load(fid)
    d, lo, hi = DENSITY[kind]
    want = int(np.clip(area(v, f) / 100 * d, lo, hi))
    if len(f) > want:
        v, f = fast_simplification.simplify(v.astype(np.float32), f.astype(np.int32), target_count=want, agg=7)
    return fid, np.asarray(v, np.float32), np.asarray(f, np.int32)


def main():
    n = names()
    sides = lambda q: [q.replace("{s}", s) for s in ("left", "right")] if "{s}" in q else [q]
    groups = {k: ("muscle", [m for q in ps for m in sides(q)]) for k, (_, ps) in MUSCLES.items()}
    groups["~tendons"] = ("tendon", [m for q in TENDONS for m in sides(q)])
    groups["~eyes"] = ("eye", EYES)
    used = {m for _, ms in groups.values() for m in ms}
    groups["~bones"] = ("bone", [m for m in n if re.search(BONES, m) and not re.search(NOT_BONES, m) and m not in used])
    jobs = [(n[m], kind) for kind, ms in groups.values() for m in ms]
    with ProcessPoolExecutor() as ex:
        done = {fid: (v, f) for fid, v, f in ex.map(light, jobs, chunksize=4)}
    data, total = {}, 0
    lo = np.min([done[i][0].min(0) for i, _ in jobs], axis=0)
    hi = np.max([done[i][0].max(0) for i, _ in jobs], axis=0)
    print("source box", lo, hi)
    for k, (_, ms) in groups.items():
        vs, fs, at = [], [], 0
        for m in ms:
            v, f = done[n[m]]
            vs.append(v); fs.append(f + at); at += len(v)
        v, f = np.concatenate(vs), np.concatenate(fs)
        # The source is in millimetres with z up and the front towards -y.
        v = np.stack([v[:, 0], v[:, 2] - lo[2], -v[:, 1]], 1) / 1000
        data[k + "/v"], data[k + "/f"] = v.astype(np.float32), f.astype(np.int32)
        total += len(f)
    mid = (data["~bones/v"][:, 2].min() + data["~bones/v"][:, 2].max()) / 2
    for k in groups:
        data[k + "/v"][:, 2] -= mid
    np.savez(OUT + "/meshes.npz", **data)
    print("triangles", total, "height", (hi - lo)[2] / 1000)


if __name__ == "__main__":
    main()
