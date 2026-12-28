"""Step 2: python pack.py <out> <file>
Turns <out>/meshes.npz into the file of the app: for each point its place, normal, shade (ambient occlusion), how much of a
tendon it is, and two numbers that run across and along the fibres. See MuscleMesh in core/domain for the layout."""
import math, os, struct, sys
import numpy as np
from scipy.sparse import coo_matrix
from scipy.sparse.csgraph import connected_components
from trimesh import Trimesh
from trimesh.ray.ray_pyembree import RayMeshIntersector
from parts import MUSCLES

OUT, FILE = sys.argv[1], sys.argv[2]
d = np.load(OUT + "/meshes.npz")
V = {k[:-2]: d[k].astype(np.float64) for k in d.files if k.endswith("/v")}
F = {k[:-2]: d[k].astype(np.int64) for k in d.files if k.endswith("/f")}

# Fibres that meet at one place (x for the left side of the body, y, z), or that all run one way (for the left side).
MEET = {
    "pec_upper": (0.165, 1.305, 0.02), "pec_middle": (0.17, 1.29, 0.02), "pec_lower": (0.17, 1.28, 0.02),
    "lats": (0.165, 1.27, -0.02), "delt_front": (0.215, 1.17, -0.01), "delt_side": (0.215, 1.17, -0.02), "delt_rear": (0.215, 1.17, -0.03),
    "trap_upper": (0.16, 1.36, -0.06), "trap_middle": (0.17, 1.36, -0.07), "trap_lower": (0.10, 1.33, -0.11),
    "temporalis": (0.055, 1.52, 0.03), "glute_med": (0.17, 0.83, -0.03), "glute_min": (0.17, 0.83, -0.03), "infraspinatus": (0.18, 1.33, -0.05),
    "subscapularis": (0.17, 1.33, -0.02), "pec_minor": (0.13, 1.33, 0.0),
}
ALONG = {
    "external_oblique": (-0.62, -0.78, 0.1), "internal_oblique": (-0.7, 0.71, 0.1), "transversus": (1, 0, 0), "abs": (0, 1, 0),
    "glute_max": (0.72, -0.66, 0.2), "diaphragm": (0, 1, 0), "rhomboids": (0.78, -0.62, 0), "serratus": (0.55, 0.2, -0.8), "intercostals": (0.5, -0.8, 0),
    "eye_ring": (0, 0, 1), "mouth_ring": (0, 0, 1), "scalp": (0, 0.7, 0.7),
}


def cut_sheath():
    """The flat tendon of the outer oblique muscles covers the abs. Cut it along their outer edge, so that the abs can be seen."""
    a = V["abs"]
    edges = np.linspace(a[:, 1].min(), a[:, 1].max(), 40)
    at = np.clip(np.digitize(a[:, 1], edges) - 1, 0, 38)
    wide = np.array([np.abs(a[at == i, 0]).max() if (at == i).any() else 0 for i in range(39)])
    wide = np.convolve(np.pad(wide, 2, "edge"), np.ones(5) / 5, "valid")
    for k in ("external_oblique", "internal_oblique", "transversus"):
        v, f = V[k], F[k]
        # How far outside the edge of the abs each point is; the front of the body only.
        g = np.abs(v[:, 0]) - np.interp(v[:, 1], (edges[1:] + edges[:-1]) / 2, wide) + 0.004
        g = np.where((v[:, 1] > edges[0]) & (v[:, 1] < edges[-1]) & (v[:, 2] > 0), g, 1.0)
        V[k], F[k] = keep_outside(v, f, g)


def keep_outside(v, f, g):
    """The part of a mesh where g > 0, with a clean edge: triangles on the line are cut in two."""
    points, made, out = [v], {}, []

    def between(a, b):
        key = (min(a, b), max(a, b))
        if key not in made:
            t = g[a] / (g[a] - g[b])
            made[key] = len(v) + len(made)
            points.append((v[a] + (v[b] - v[a]) * t)[None])
        return made[key]

    inside = (g[f] > 0).sum(1)
    for t in f[(inside == 1) | (inside == 2)]:
        while not (g[t[0]] > 0 and g[t[2]] <= 0):
            t = np.roll(t, 1)
        a, b, c = t
        if g[b] > 0:
            p, q = between(b, c), between(a, c)
            out += [(a, b, p), (a, p, q)]
        else:
            out.append((a, between(a, b), between(a, c)))
    return np.concatenate(points), np.concatenate([f[inside == 3], np.array(out, dtype=np.int64).reshape(-1, 3)])


def compact(k):
    used, inv = np.unique(F[k], return_inverse=True)
    V[k], F[k] = V[k][used], inv.reshape(-1, 3)


def normals(v, f):
    n = np.cross(v[f[:, 1]] - v[f[:, 0]], v[f[:, 2]] - v[f[:, 0]])
    out = np.zeros_like(v)
    for i in range(3):
        np.add.at(out, f[:, i], n)
    return out / np.maximum(np.linalg.norm(out, axis=1, keepdims=True), 1e-12)


def fibres(k, v, f):
    """Across the fibres, along them, and how much of a tendon each point is."""
    across, along, tendon = np.zeros(len(v)), np.zeros(len(v)), np.zeros(len(v))
    m = coo_matrix((np.ones(len(f) * 2), (np.r_[f[:, 0], f[:, 1]], np.r_[f[:, 1], f[:, 2]])), shape=(len(v),) * 2)
    count, part = connected_components(m, directed=False)
    for c in range(count):
        at = np.flatnonzero(part == c)
        p = v[at]
        mid = p.mean(0)
        side = 1.0 if mid[0] >= 0 else -1.0
        if k in MEET:
            q = p - np.array(MEET[k]) * (side, 1, 1)
            r = np.linalg.norm(q, axis=1)
            _, _, ax = np.linalg.svd(q - q.mean(0), full_matrices=False)
            main = q.mean(0) / np.linalg.norm(q.mean(0))
            other = np.cross(ax[2], main)
            across[at] = np.arctan2(q @ other, q @ main) * 0.12
            along[at] = r
            continue
        if k in ALONG:
            a = np.array(ALONG[k]) * (side, 1, 1)
        else:
            _, _, ax = np.linalg.svd(p - mid, full_matrices=False) if len(p) > 3 else (0, 0, np.eye(3))
            a = ax[0]
        a = a / np.linalg.norm(a)
        s = (p - mid) @ a
        w = p - mid - s[:, None] * a
        _, _, bx = np.linalg.svd(w, full_matrices=False) if len(p) > 3 else (0, 0, np.eye(3))
        across[at], along[at] = w @ bx[0] + 0.35 * (w @ bx[1]), s
        if k not in ALONG and len(p) > 40:
            # A long muscle ends in tendons: there it is much thinner than in its belly.
            bins = np.clip(((s - s.min()) / max(np.ptp(s), 1e-9) * 24).astype(int), 0, 23)
            thick = np.zeros(24)
            for b in range(24):
                q = w[bins == b]
                thick[b] = np.sqrt(((q - q.mean(0)) ** 2).sum(1).mean()) if len(q) > 2 else 0
            belly = np.percentile(thick, 85)
            slim = np.interp((s - s.min()) / max(np.ptp(s), 1e-9) * 24 - 0.5, np.arange(24), thick) / max(belly, 1e-9)
            tendon[at] = np.clip((0.52 - slim) / 0.22, 0, 1)
    return across, along, tendon


def shade(order):
    """How open to the light each point is, with the layers above it taken away."""
    rng = np.random.default_rng(1)
    z = rng.normal(size=(56, 3))
    z /= np.linalg.norm(z, axis=1, keepdims=True)
    out = {}
    layer = lambda k: MUSCLES[k][0] if k in MUSCLES else 9
    for level in (1, 2, 3):
        there = [k for k in order if layer(k) >= level]
        vs, fs, n = [], [], 0
        for k in there:
            vs.append(V[k]); fs.append(F[k] + n); n += len(V[k])
        ray = RayMeshIntersector(Trimesh(np.concatenate(vs), np.concatenate(fs), process=False))
        for k in there:
            if layer(k) != level and not (level == 1 and layer(k) == 9):
                continue
            v, nn = V[k], N[k]
            dirs = np.where((z @ nn.T).T[..., None] > 0, z[None], -z[None])
            weight = np.einsum("vij,vj->vi", dirs, nn)
            o = np.repeat(v + nn * 0.0012, len(z), 0)
            hit = ray.intersects_first(o, dirs.reshape(-1, 3))
            free = (hit < 0).reshape(len(v), -1)
            # Something further than a hand's width away hardly shades.
            out[k] = (free * weight).sum(1) / weight.sum(1)
    return out


def best_side(order):
    """From where each muscle is seen best, as (yaw, pitch), when the layers above it are taken away."""
    rng = np.random.default_rng(2)
    out = {}
    turns = [(math.radians(y), math.radians(p)) for y in range(-180, 180, 15) for p in (3, 25, -20)]
    for level in (1, 2, 3):
        there = [k for k in order if k not in MUSCLES or MUSCLES[k][0] >= level]
        vs, fs, n = [], [], 0
        for k in there:
            vs.append(V[k]); fs.append(F[k] + n); n += len(V[k])
        ray = RayMeshIntersector(Trimesh(np.concatenate(vs), np.concatenate(fs), process=False))
        for k in there:
            if k not in MUSCLES or MUSCLES[k][0] != level:
                continue
            # A muscle that lies apart on both sides is shown on the person's right.
            apart = np.abs(V[k][:, 0]).min() >= 0.012
            pick = np.flatnonzero((V[k][:, 0] < 0) | (not apart))
            pick = rng.choice(pick, min(500, len(pick)), replace=False)
            v, n = V[k][pick], N[k][pick]
            best = (-1, 0, 0)
            for yaw, pitch in turns:
                d = np.array([math.sin(yaw) * math.cos(pitch), math.sin(pitch), math.cos(yaw) * math.cos(pitch)])
                face = n @ d
                on = face > 0.05
                if not on.any():
                    continue
                free = ray.intersects_first(v[on] + n[on] * 0.0012, np.repeat(d[None], on.sum(), 0)) < 0
                # A level look from the front or the back is easier to read than a tilted one.
                seen = (free * face[on]).sum() / len(v) * (1 if abs(pitch) < 0.1 else 0.85) * (1 + 0.08 * abs(math.cos(yaw)))
                best = max(best, (seen, yaw, pitch))
            out[k] = best
    return out


cut_sheath()
order = list(MUSCLES) + ["~tendons", "~bones", "~eyes"]
for k in order:
    compact(k)
N = {k: normals(V[k], F[k]) for k in order}
light = shade(order)
sides = best_side(order)
print('hardly seen:', [(k, round(s[0], 3)) for k, s in sides.items() if s[0] < 0.02])
lo = np.min([V[k].min(0) for k in order], 0)
hi = np.max([V[k].max(0) for k in order], 0)
size = float((hi - lo).max())
head, points, tris = [], [], []
for k in order:
    v, f = V[k], F[k]
    assert len(v) < 65536, k
    across, along, tendon = fibres(k, v, f) if k in MUSCLES else (np.zeros(len(v)), np.zeros(len(v)), np.zeros(len(v)))
    if k == "~eyes":
        # The iris: a dark spot at the front of each eye.
        for side in (v[:, 0] > 0, v[:, 0] <= 0):
            e = v[side]
            mid = (e.min(0) + e.max(0)) / 2
            away = np.linalg.norm((e - mid)[:, :2], axis=1) / (np.ptp(e, axis=0).max() / 2)
            tendon[side] = np.clip((0.52 - away) / 0.06, 0, 1) * (e[:, 2] > mid[2])
    p = np.round((v - lo) / size * 65535).astype(np.uint16)
    n = np.round(N[k] * 127).astype(np.int8)
    rec = np.zeros(len(v), dtype=[("p", "<u2", 3), ("a", "u1"), ("t", "u1"), ("n", "i1", 3), ("i", "u1"), ("f", "<i2", 2)])
    rec["p"], rec["n"], rec["i"] = p, n, order.index(k)
    rec["a"], rec["t"] = np.round(np.clip(light[k], 0, 1) * 255), np.round(tendon * 255)
    # Tenths of a millimetre.
    rec["f"] = np.stack([np.clip(across * 10000, -32000, 32000), np.clip(along * 10000, -32000, 32000)], 1).astype(np.int16)
    # Neighbouring triangles one after the other are drawn faster.
    f = f[np.argsort(p[f].astype(np.int64).mean(1) @ (65536 * 4, 1, 256))]
    head.append((k, MUSCLES[k][0] if k in MUSCLES else 0, len(v), len(f)))
    points.append(rec.tobytes()); tris.append(f.astype("<u2").tobytes())
# The numbers of the muscles in the flat pictures (flat.py), for the app.
open(os.path.join(os.path.dirname(FILE), "names.txt"), "w").write("\n".join(order) + "\n")
with open(FILE, "wb") as o:
    o.write(b"ESFM" + struct.pack("<HH4f", 1, len(order), *lo, size))
    for k, layer, nv, nf in head:
        name = k.encode()
        o.write(struct.pack("<B", len(name)) + name + struct.pack("<BIIff", layer, nv, nf, *sides.get(k, (0, 0, 0))[1:]))
    for part in points + tris:
        o.write(part)
print(len(order), "parts", sum(h[2] for h in head), "points", sum(h[3] for h in head), "triangles")
