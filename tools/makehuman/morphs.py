"""Body shapes for age and weight, as glTF morph targets (loaded by export.py after build.py).

Each target is the same MakeHuman body rebuilt at the far end of one trait, minus the athletic base body. The
vertex order never changes, so the difference is a plain offset per vertex. MakeHuman also moves the skeleton a little
(an older body is slightly taller there); that part is taken out with the skin weights, so every target fits the
base skeleton and the app can pose and mix them freely.

The app picks the weights in `BodyShape` (core/domain). Names are kept in the GLB but read by index: keep this order."""
import numpy as np

def _limbs(kind, arm, leg):
    return [(f"{d}/{side}-{part}-{kind}", w) for d, parts, w in (("arms", ("upperarm", "lowerarm"), arm), ("legs", ("upperleg", "lowerleg"), leg))
            for part in parts for side in "lr"]

# name: (macros, how much of the calisthenics definition stays, extra detail targets)
SHAPES = {
    "heavy": (dict(weight=1.0, muscle=0.6, proportions=0.6), 0.25, _limbs("fat-incr", 0.9, 0.8) + [
        ("head/head-fat-incr", 0.8), ("neck/neck-double-incr", 0.7), ("stomach/stomach-pregnant-incr", 0.35),
        ("stomach/stomach-tone-decr", 0.8), ("torso/measure-waist-circ-incr", 0.8), ("torso/measure-hips-circ-incr", 0.4),
        ("torso/measure-underbust-circ-incr", 0.4), ("torso/torso-vshape-decr", 0.3)]),
    "light": (dict(weight=0.0, muscle=0.6), 0.5, _limbs("fat-decr", 0.6, 0.6) + [("head/head-fat-decr", 0.4)]),
    "soft": (dict(muscle=0.35, proportions=0.7), 0.15, [("stomach/stomach-tone-decr", 0.6)]),
    "old": (dict(age=1.0), 1.0, []),
}
# Ageing shows on the face, neck and torso. MakeHuman also lengthens and turns the limbs of its old body, which would
# bend ours at the knees and toes, so that part is faded out.
OLD_KEEP = [("thigh", 0.4), ("calf", 0.0), ("foot", 0.0), ("ball", 0.0), ("clavicle", 0.8), ("upperarm", 0.4), ("lowerarm", 0.2),
            ("hand", 0.0), ("thumb", 0.0), ("index", 0.0), ("middle", 0.0), ("ring", 0.0), ("pinky", 0.0)]

def _co(o): return np.array([v.co[:] for v in o.data.vertices], np.float64)

def _weights(o, bones):
    gi = {g.index: bones[g.name] for g in o.vertex_groups if g.name in bones}
    w = np.zeros((len(o.data.vertices), len(bones)))
    for v in o.data.vertices:
        for g in v.groups:
            if g.group in gi: w[v.index, gi[g.group]] += g.weight
    s = w.sum(1, keepdims=True); s[s == 0] = 1
    return w / s

def _snapshot(root, body):
    eyes = [o for o in bpy.data.objects if o.type == 'MESH' and o is not body][0]
    bones = {b.name: i for i, b in enumerate(root.data.bones)}
    heads = np.array([b.head_local[:] for b in root.data.bones])
    keep = np.array([next((k for n, k in OLD_KEEP if b.name.startswith(n)), 1.0) for b in root.data.bones])
    return dict(keep=keep, body=_co(body), eyes=_co(eyes), heads=heads, wb=_weights(body, bones), we=_weights(eyes, bones))

def shape_offsets(sex, macros):
    """{target name: (body offsets, eye offsets)}. Leaves the scene ready for the final build() of the base body."""
    base = _snapshot(*build(sex, macros)); out = {}
    for name, (change, definition, extra) in SHAPES.items():
        s = _snapshot(*build(sex, {**macros, **change}, definition, extra))
        assert s["body"].shape == base["body"].shape, "the vertex order changed"
        moved = s["heads"] - base["heads"]
        body, eyes = (s[o] - base[o] - base[w] @ moved for o, w in (("body", "wb"), ("eyes", "we")))
        if name == "old": body *= (base["wb"] @ base["keep"])[:, None]
        out[name] = (body, eyes)
    return out

def add_shape_keys(o, offsets, source=None):
    """[source] maps extra vertices (the hair shell) to the body vertex they were copied from."""
    n = len(o.data.vertices)
    base = _co(o)
    o.shape_key_add(name="Basis", from_mix=False)
    for name, d in offsets.items():
        full = np.zeros((n, 3)); full[:len(d)] = d
        for new, old in (source or {}).items(): full[new] = d[old]
        k = o.shape_key_add(name=name, from_mix=False)
        k.data.foreach_set("co", (base + full).astype(np.float32).ravel())
        k.value = 0.0
