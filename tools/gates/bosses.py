"""The four opponents of the Gates, as pictures: original creatures, built from our own body and drawn with Blender.
Uses the helpers of the film (esf.py, act.py and stage.py, in the folder `film` beside this repository).
blender -b --factory-startup -P tools/gates/bosses.py -- FOLDER [name,name] [scale %] [samples]"""
import math
import os
import random
import sys

FILM = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', '..', 'film'))
sys.path.insert(0, FILM)
import bpy  # noqa: E402
import numpy as np  # noqa: E402
from mathutils import Matrix, Vector  # noqa: E402

from act import body, full  # noqa: E402
from esf import Athlete, V, _mesh, box, boxes, camera, haze, light, material, nodes, reset, rod, sky, still  # noqa: E402

BRASS = (.80, .50, .20)


# ---------------------------------------------------------------- the body
def creature(name, pose, bulk, mats, voxel=.012, rough=0.0, plates=0.0, size=1.0, without=()):
    """Our own body in a pose, every limb as thick as the creature needs, with a new skin over all of it.
    bulk: {start of a bone's name: thickness}. without: bones whose part of the body shrinks away."""
    a = Athlete('rafael', shapes=False)
    q = full(a, pose)
    p, root = body(a, q)
    P = a.solve(p, root)
    X, tri = a.whole
    X = np.column_stack([X, np.ones(len(X))])
    out = np.zeros((len(X), 3))
    for j, k in enumerate(a.names):
        w = a.skinw[:, j]
        if not w.any():
            continue
        t = .12 if any(k.startswith(b) for b in without) else next((v for b, v in bulk.items() if k.startswith(b)), 1.0)
        t = t if isinstance(t, tuple) else (t, .12 if t == .12 else 1.0, t)
        M = np.array(P[k] @ Matrix.Diagonal((*t, 1)) @ a.M0[k].inverted())
        out += w[:, None] * (X @ M.T)[:, :3]
    joints = {k: m.translation * size for k, m in P.items()}
    for o in list(a.objs.values()) + [a.rig]:
        bpy.data.objects.remove(o)
    o = _mesh(name, out * size, tri, mats=mats)
    r = o.modifiers.new('skin', 'REMESH')
    r.mode, r.voxel_size, r.use_smooth_shade = 'VOXEL', voxel, True
    if plates:
        t = bpy.data.textures.new('plates', 'VORONOI')
        t.noise_scale, t.distance_metric, t.weight_1, t.weight_2 = .16 * size, 'DISTANCE', -1, 1
        d = o.modifiers.new('plates', 'DISPLACE')
        d.texture, d.texture_coords, d.strength, d.mid_level = t, 'GLOBAL', plates, .25
    if rough:
        t = bpy.data.textures.new('rough', 'CLOUDS')
        t.noise_scale, t.noise_depth = .07 * size, 4
        d = o.modifiers.new('rough', 'DISPLACE')
        d.texture, d.texture_coords, d.strength, d.mid_level = t, 'GLOBAL', rough, .5
    return o, joints


def cracked(name, dark, pale, seam, glow=0.0, scale=5.0, width=.045, rough=.85, metal=0.0, deep=.02):
    """Stone or coal: two tones, and seams between the pieces that can glow."""
    m = material(name, dark, rough, metal, .4)
    nt, b, add, link = nodes(m)
    tc = add('ShaderNodeTexCoord')
    n = add('ShaderNodeTexNoise')
    n.inputs['Scale'].default_value, n.inputs['Detail'].default_value = 7, 9
    mx = add('ShaderNodeMix', data_type='RGBA')
    mx.inputs[0].default_value = .16
    v = add('ShaderNodeTexVoronoi', feature='DISTANCE_TO_EDGE')
    v.inputs['Scale'].default_value = scale
    e = add('ShaderNodeMapRange', interpolation_type='SMOOTHSTEP')
    e.inputs[1].default_value, e.inputs[2].default_value, e.inputs[3].default_value, e.inputs[4].default_value = 0, width, 1, 0
    tone = add('ShaderNodeValToRGB')
    tone.color_ramp.elements[0].position, tone.color_ramp.elements[1].position = .38, .72
    tone.color_ramp.elements[0].color, tone.color_ramp.elements[1].color = (*dark, 1), (*pale, 1)
    col = add('ShaderNodeMix', data_type='RGBA')
    col.inputs[7].default_value = (*[c * .12 for c in dark], 1)
    link(tc.outputs['Object'], n.inputs['Vector'])
    link(tc.outputs['Object'], mx.inputs[6])
    link(n.outputs['Color'], mx.inputs[7])
    link(mx.outputs[2], v.inputs['Vector'])
    link(v.outputs[0], e.inputs[0])
    link(n.outputs['Fac'], tone.inputs[0])
    link(e.outputs[0], col.inputs[0])
    link(tone.outputs[0], col.inputs[6])
    link(col.outputs[2], b.inputs['Base Color'])
    h = add('ShaderNodeMath', operation='MULTIPLY_ADD')
    h.inputs[1].default_value = -1.6
    link(e.outputs[0], h.inputs[0])
    link(n.outputs['Fac'], h.inputs[2])
    bp = add('ShaderNodeBump')
    bp.inputs['Strength'].default_value, bp.inputs['Distance'].default_value = .9, deep
    link(h.outputs[0], bp.inputs['Height'])
    link(bp.outputs[0], b.inputs['Normal'])
    if glow:
        big = add('ShaderNodeTexNoise')
        big.inputs['Scale'].default_value = 2.2
        r = add('ShaderNodeMapRange', interpolation_type='SMOOTHSTEP')
        r.inputs[1].default_value, r.inputs[2].default_value, r.inputs[4].default_value = .38, .66, glow
        k = add('ShaderNodeMath', operation='MULTIPLY')
        link(tc.outputs['Object'], big.inputs['Vector'])
        link(big.outputs['Fac'], r.inputs[0])
        link(r.outputs[0], k.inputs[0])
        link(e.outputs[0], k.inputs[1])
        b.inputs['Emission Color'].default_value = (*seam, 1)
        link(k.outputs[0], b.inputs['Emission Strength'])
    return m


def worn(name, base, rough=.45, metal=1.0, scale=9.0, stain=(.05, .04, .03)):
    """Old metal: stains and scratches."""
    m = material(name, base, rough, metal)
    nt, b, add, link = nodes(m)
    tc, n, r = add('ShaderNodeTexCoord'), add('ShaderNodeTexNoise'), add('ShaderNodeValToRGB')
    n.inputs['Scale'].default_value, n.inputs['Detail'].default_value = scale, 10
    r.color_ramp.elements[0].position, r.color_ramp.elements[1].position = .40, .62
    r.color_ramp.elements[0].color, r.color_ramp.elements[1].color = (*stain, 1), (*base, 1)
    q = add('ShaderNodeMapRange')
    q.inputs[1].default_value, q.inputs[2].default_value, q.inputs[3].default_value, q.inputs[4].default_value = .35, .65, .85, rough
    bp = add('ShaderNodeBump')
    bp.inputs['Strength'].default_value, bp.inputs['Distance'].default_value = .35, .01
    link(tc.outputs['Object'], n.inputs['Vector'])
    link(n.outputs['Fac'], r.inputs[0])
    link(n.outputs['Fac'], q.inputs[0])
    link(n.outputs['Fac'], bp.inputs['Height'])
    link(r.outputs[0], b.inputs['Base Color'])
    link(q.outputs[0], b.inputs['Roughness'])
    link(bp.outputs[0], b.inputs['Normal'])
    return m


def slabs(name, base, rough=.3, size=1.1, joint=(.004, .004, .005)):
    """A floor of large polished stones."""
    m = material(name, base, rough, 0, .6)
    nt, b, add, link = nodes(m)
    tc, br, n = add('ShaderNodeTexCoord'), add('ShaderNodeTexBrick'), add('ShaderNodeTexNoise')
    br.offset = 0
    br.inputs['Scale'].default_value = 1 / size
    br.inputs['Brick Width'].default_value, br.inputs['Row Height'].default_value = 1, 1
    br.inputs['Mortar Size'].default_value, br.inputs['Mortar Smooth'].default_value = .012, .3
    br.inputs['Color1'].default_value = (*base, 1)
    br.inputs['Color2'].default_value = (*[c * .62 for c in base], 1)
    br.inputs['Mortar'].default_value = (*joint, 1)
    n.inputs['Scale'].default_value, n.inputs['Detail'].default_value = 3.5, 10
    q = add('ShaderNodeMapRange')
    q.inputs[1].default_value, q.inputs[2].default_value, q.inputs[3].default_value, q.inputs[4].default_value = .35, .7, rough * .5, rough * 1.7
    h, bp = add('ShaderNodeMath', operation='MULTIPLY_ADD'), add('ShaderNodeBump')
    h.inputs[1].default_value = -1.0
    bp.inputs['Strength'].default_value, bp.inputs['Distance'].default_value = .5, .012
    mp = add('ShaderNodeMapping')
    mp.inputs['Location'].default_value = (size / 2, 0, 0)
    link(tc.outputs['Object'], mp.inputs['Vector'])
    link(mp.outputs[0], br.inputs['Vector'])
    link(tc.outputs['Object'], n.inputs['Vector'])
    link(br.outputs['Color'], b.inputs['Base Color'])
    link(n.outputs['Fac'], q.inputs[0])
    link(q.outputs[0], b.inputs['Roughness'])
    link(br.outputs['Fac'], h.inputs[0])
    link(n.outputs['Fac'], h.inputs[2])
    link(h.outputs[0], bp.inputs['Height'])
    link(bp.outputs[0], b.inputs['Normal'])
    return m


def glowing(name, color, power):
    return material(name, (0, 0, 0), emit=color, strength=power)


# ---------------------------------------------------------------- the place
def tube(points, r, mat, closed=False, name='tube', flat=None):
    cu = bpy.data.curves.new(name, 'CURVE')
    cu.dimensions, cu.bevel_depth, cu.bevel_resolution = '3D', r, 3
    s = cu.splines.new('POLY')
    s.points.add(len(points) - 1)
    for p, q in zip(s.points, points):
        p.co = (*q, 1)
    s.use_cyclic_u = closed
    s.use_smooth = True
    cu.materials.append(mat)
    o = bpy.data.objects.new(name, cu)
    bpy.context.collection.objects.link(o)
    return o


def pointed(half, spring, y, n=16, x=0.0, base=0.0):
    """The line of a pointed arch, from the floor on the left to the floor on the right."""
    R = half * 1.6
    top = math.acos((R - half) / R)
    right = [(x + half - R + R * math.cos(t), y, spring + R * math.sin(t)) for t in np.linspace(0, top, n)]
    left = [(2 * x - p[0], y, p[2]) for p in right]
    return [(x - half, y, base)] + left + right[-2::-1] + [(x + half, y, base)]


def wall_arch(half, spring, y, thick, mat, wide=9.0, high=9.0):
    """A wall with a pointed opening, between y and y + thick."""
    line = pointed(half, spring, 0)
    pts = [(p[0], p[2]) for p in line]
    n = len(pts)
    # Outer points: one for each point of the arch, on the edge of the wall.
    out = [(-wide, 0)] + [(-wide + 2 * wide * i / (n - 3), high) if 0 < i < n - 3 else (-wide if i == 0 else wide, high) for i in range(n - 2)] + [(wide, 0)]
    v = [(px, y + d, pz) for d in (0, thick) for px, pz in pts + out]
    f = []
    for i in range(n - 1):
        f += [(i, i + 1, n + i + 1, n + i), (2 * n + i, 3 * n + i, 3 * n + i + 1, 2 * n + i + 1), (i, 2 * n + i, 2 * n + i + 1, i + 1)]
    me = bpy.data.meshes.new('wall')
    me.from_pydata(v, [], f)
    me.materials.append(mat)
    o = bpy.data.objects.new('wall', me)
    bpy.context.collection.objects.link(o)
    return o


def hall(half, spring, ys, wall, trim, floor):
    """Arches one behind the other, the same on both sides."""
    for y in ys:
        wall_arch(half, spring, y, .5, wall)
        tube(pointed(half - .02, spring, y - .04), .07, trim)
        tube(pointed(half + .30, spring, y - .02), .04, trim)
        for sg in (-1, 1):
            rod((sg * (half + .16), y - .10, 0), (sg * (half + .16), y - .10, spring), .10, trim)
    box('floor', (30, 40, .2), (0, 8, -.1), floor)


def chain(points, link, mat, thick=.18):
    """Real links along a line, each turned a quarter against the one before."""
    me = bpy.data.meshes.get('link')
    if me is None or me.materials[0] is not mat:
        import bmesh
        bm = bmesh.new()
        N, K = 20, 8
        ring = []
        for i in range(N):
            t = 2 * math.pi * i / N
            c = V(math.cos(t) * .5, 0, math.sin(t) * .5 + (.35 if math.sin(t) > 0 else -.35))
            d = V(math.cos(t), 0, math.sin(t))
            ring.append([bm.verts.new(c + (d * math.cos(u) + V(0, 1, 0) * math.sin(u)) * thick) for u in np.linspace(0, 2 * math.pi, K, endpoint=False)])
        for i in range(N):
            for k in range(K):
                bm.faces.new((ring[i][k], ring[(i + 1) % N][k], ring[(i + 1) % N][(k + 1) % K], ring[i][(k + 1) % K]))
        me = bpy.data.meshes.new('link')
        bm.to_mesh(me)
        bm.free()
        for p in me.polygons:
            p.use_smooth = True
        me.materials.append(mat)
    pts = [Vector(p) for p in points]
    step = link * 1.32
    d, i, k = 0.0, 0, 0
    while i < len(pts) - 1:
        a, b = pts[i], pts[i + 1]
        L = (b - a).length
        if d > L:
            d -= L
            i += 1
            continue
        o = bpy.data.objects.new('link', me)
        o.location = a + (b - a) * (d / L)
        o.scale = (link, link, link)
        o.rotation_mode = 'QUATERNION'
        o.rotation_quaternion = (b - a).to_track_quat('Z', 'Y') @ Matrix.Rotation(math.pi / 2 * (k % 2), 3, 'Z').to_quaternion()
        bpy.context.collection.objects.link(o)
        d += step
        k += 1


def sparks(n, where, mat, small=.004, large=.016, seed=1):
    """Loose pieces in the air. where(random) gives a place."""
    rng = random.Random(seed)
    items = []
    for _ in range(n):
        s = rng.uniform(small, large) * rng.random() + small
        items.append((*where(rng), s, s, s * rng.uniform(1, 2.5)))
    return boxes('sparks', items, mat)


def scene(samples, scale):
    sc = reset(1200, 1200, samples, rays=True)
    sky((.0015, .002, .004), (.004, .005, .009), 1.0)
    sc.render.resolution_percentage = scale
    return sc


def air(color, near=5.5, far=17.0, most=.85, strength=1.0):
    """The air of the hall: things further away take its colour. Clean, where real fog is full of noise."""
    for m in bpy.data.materials:
        if m.get('far'):
            haze(m, color, near, far, most, strength)


def far(*mats):
    for m in mats:
        m['far'] = True
    return mats[0] if len(mats) == 1 else mats


def halo(at, r, color, power, tall=1.0):
    """Light that hangs in the air, soft towards its edge."""
    m = material('halo', (0, 0, 0))
    nt, b, add, link = nodes(m)
    tc, mp, g = add('ShaderNodeTexCoord'), add('ShaderNodeMapping'), add('ShaderNodeTexGradient', gradient_type='SPHERICAL')
    pw = add('ShaderNodeMath', operation='POWER')
    pw.inputs[1].default_value = 2.2
    k = add('ShaderNodeMath', operation='MULTIPLY')
    k.inputs[1].default_value = power
    em, tr, ad = add('ShaderNodeEmission'), add('ShaderNodeBsdfTransparent'), add('ShaderNodeAddShader')
    em.inputs[0].default_value = (*color, 1)
    link(tc.outputs['Object'], mp.inputs[0])
    link(mp.outputs[0], g.inputs[0])
    link(g.outputs['Fac'], pw.inputs[0])
    link(pw.outputs[0], k.inputs[0])
    link(k.outputs[0], em.inputs[1])
    link(tr.outputs[0], ad.inputs[0])
    link(em.outputs[0], ad.inputs[1])
    link(ad.outputs[0], nt.nodes['Material Output'].inputs['Surface'])
    m.surface_render_method = 'BLENDED'
    me = bpy.data.meshes.new('halo')
    me.from_pydata([(-1, 0, -1), (1, 0, -1), (1, 0, 1), (-1, 0, 1)], [], [(0, 1, 2, 3)])
    me.materials.append(m)
    o = bpy.data.objects.new('halo', me)
    o.location, o.scale = at, (r, 1, r * tall)
    o.visible_shadow = False
    bpy.context.collection.objects.link(o)
    return o


def rays(top, bottom, half_top, half_bottom, color, power, n=7, seed=3):
    """Shafts of light from a window, one card for each, strongest above."""
    rng = random.Random(seed)
    top, bottom = Vector(top), Vector(bottom)
    m = material('ray', (0, 0, 0))
    nt, b, add, link = nodes(m)
    uv = add('ShaderNodeUVMap')
    sp = add('ShaderNodeSeparateXYZ')
    side = add('ShaderNodeMath', operation='PINGPONG')
    side.inputs[1].default_value = .5
    soft = add('ShaderNodeMapRange', interpolation_type='SMOOTHERSTEP')
    soft.inputs[1].default_value, soft.inputs[2].default_value = 0, .5
    k, k2 = add('ShaderNodeMath', operation='MULTIPLY'), add('ShaderNodeMath', operation='MULTIPLY')
    k2.inputs[1].default_value = power
    em, tr, ad = add('ShaderNodeEmission'), add('ShaderNodeBsdfTransparent'), add('ShaderNodeAddShader')
    em.inputs[0].default_value = (*color, 1)
    link(uv.outputs[0], sp.inputs[0])
    link(sp.outputs[0], side.inputs[0])
    link(side.outputs[0], soft.inputs[0])
    link(soft.outputs[0], k.inputs[0])
    link(sp.outputs[1], k.inputs[1])
    link(k.outputs[0], k2.inputs[0])
    link(k2.outputs[0], em.inputs[1])
    link(tr.outputs[0], ad.inputs[0])
    link(em.outputs[0], ad.inputs[1])
    link(ad.outputs[0], nt.nodes['Material Output'].inputs['Surface'])
    m.surface_render_method = 'BLENDED'
    for i in range(n):
        c = (i + .5) / n * 2 - 1
        w = rng.uniform(.5, 1.2) / n
        me = bpy.data.meshes.new('ray')
        y = rng.uniform(-.25, .25)
        me.from_pydata([bottom + V((c - w) * half_bottom, y, 0), bottom + V((c + w) * half_bottom, y, 0), top + V((c + w) * half_top, y, 0), top + V((c - w) * half_top, y, 0)], [], [(0, 1, 2, 3)])
        l = me.uv_layers.new(name='uv')
        for q, t in zip(l.data, ((0, 0), (1, 0), (1, 1), (0, 1))):
            q.uv = t
        me.materials.append(m)
        o = bpy.data.objects.new('ray', me)
        o.visible_shadow = False
        bpy.context.collection.objects.link(o)


def skirt(j, wide, deep, long, metal, belt, n=11):
    """A belt with plates that hang around the hips."""
    c = j['pelvis'] + V(0, 0, .02)
    tube([(c.x + wide * math.cos(t), c.y + deep * math.sin(t), c.z + .05) for t in np.linspace(0, 2 * math.pi, 48, endpoint=False)], .032, belt, True)
    for i in range(n):
        t = 2 * math.pi * i / n - math.pi / 2
        h = long * (1.0 if i == 0 else .80 if i % 2 else .66)
        o = box('plate', (2.2 * math.pi * wide / n * .92, .028, h), (0, 0, 0), metal, bevel=.012)
        out = V(math.cos(t), math.sin(t), 0)
        o.location = c + V(wide * 1.04 * out.x, deep * 1.06 * out.y, .03 - h / 2) + out * h * .13
        o.rotation_mode = 'XYZ'
        o.rotation_euler = (Matrix.Rotation(t - math.pi / 2, 3, 'Z') @ Matrix.Rotation(.26, 3, 'X')).to_euler()


# ---------------------------------------------------------------- the four
def warden(samples, scale):
    """The Stone Warden of the Iron Vault: a mountain on its fists in front of a round door."""
    scene(samples, scale)
    stone = cracked('stone', (.085, .080, .078), (.34, .31, .28), (1, .30, .04), glow=2.6, scale=3.0, width=.026)
    iron = worn('iron', (.20, .20, .22), .42)
    brass = worn('brass', BRASS, .30, stain=(.10, .06, .02))
    hall(2.5, 2.1, (1.6, 4.0), cracked('wall', (.030, .032, .038), (.07, .07, .08), (0, 0, 0), scale=.9, width=.015), iron, slabs('floor', (.055, .050, .046), .26))
    far(*[m for m in bpy.data.materials if m.name.split('.')[0] in ('wall', 'floor')])
    # The door: rings, bolts and the light around it.
    y = 6.0
    for r, t, m in ((2.05, .16, iron), (1.62, .07, brass), (1.02, .10, iron), (.52, .06, brass)):
        tube([(r * math.cos(t0), y - .2, 1.95 + r * math.sin(t0)) for t0 in np.linspace(0, 2 * math.pi, 64, endpoint=False)], t, m, True)
    rod((0, y - .15, 1.95), (0, y + .3, 1.95), 2.02, iron, sides=64)
    for i in range(12):
        t0 = math.pi / 6 * i
        rod((1.02 * math.cos(t0), y - .2, 1.95 + 1.02 * math.sin(t0)), (1.62 * math.cos(t0), y - .2, 1.95 + 1.62 * math.sin(t0)), .055, brass)
        rod((1.84 * math.cos(t0 + .26), y - .32, 1.95 + 1.84 * math.sin(t0 + .26)), (1.84 * math.cos(t0 + .26), y - .1, 1.95 + 1.84 * math.sin(t0 + .26)), .09, iron)
    tube([(2.28 * math.cos(t0), y + .1, 1.95 + 2.28 * math.sin(t0)) for t0 in np.linspace(0, 2 * math.pi, 64, endpoint=False)], .05, glowing('gap', (1, .38, .07), 5), True)
    pose = dict(root=(0, 0, -.13), pelvis=(8, 0, 0), spine=(10, 0, 0), neck=(6, 0, 0), head=(8, 0, 0), shrug=12,
                hl=(.66, -.10, 1.32), hr=(-.66, -.10, 1.32), el=(.5, -.35, -1), er=(-.5, -.35, -1), dl=(.05, -.15, 1), dr=(-.05, -.15, 1), pl=(1, 0, 0), pr=(-1, 0, 0), curl=8, thumb=10,
                fl=(.40, .04, .08), fr=(-.40, .04, .08), kl=(.8, -1, 0), kr=(-.8, -1, 0), tl=(0, 0, 30), tr=(0, 0, -30))
    o, j = creature('warden', pose, {'upperarm': 2.0, 'lowerarm': 2.0, 'hand': 1.7, 'thumb': 1.5, 'index': 1.6, 'middle': 1.6, 'ring': 1.6, 'pinky': 1.6, 'clavicle': 1.8, 'spine_03': (1.55, 1, 1.7),
                                           'spine': 1.6, 'pelvis': 1.35, 'thigh': 1.75, 'calf': 1.9, 'foot': 1.4, 'neck': 1.8, 'Head': (.9, .8, .9)},
                    [stone], voxel=.014, plates=.11, rough=.05, size=1.35)
    skirt(j, .285, .25, .36, iron, brass)
    # A helm like a closed gate: a block with one line of light, and iron rings on the arms.
    H = j['Head'] + V(0, -.08, .05)
    box('helm', (.30, .34, .32), H, iron, (.10, 0, 0), .035)
    box('ridge', (.05, .40, .36), H + V(0, -.02, .02), brass, (.10, 0, 0), .012)
    for sg in (-1, 1):
        box('eye', (.105, .02, .022), H + V(sg * .085, -.172, .02), glowing('eye', (1, .36, .05), 5), (.10, 0, 0))
        a, b = j[f'lowerarm_{"l" if sg > 0 else "r"}'], j[f'hand_{"l" if sg > 0 else "r"}']
        for t0, r in ((.35, .185), (.62, .180), (.88, .160)):
            c = a.lerp(b, t0)
            d = (b - a).normalized() * .035
            rod(c - d, c + d, r, iron if t0 != .62 else brass, sides=28)
    halo((0, 5.2, 1.95), 4.2, (1, .40, .10), .50)
    halo((0, 1.4, .2), 3.4, (1, .55, .25), .16, .35)
    air((.085, .038, .014), 6.5, 13, .7)
    light('AREA', (0, 5.0, 2.6), (0, 0, 1.0), 420, (1, .52, .20), 3)
    for sg in (-1, 1):
        light('AREA', (sg * .75, 1.9, 3.9), (0, -.1, 1.5), 210, (1, .52, .20), .7)
        box('leaf', (.30, .95, 5.2), (sg * (.66 * 1.35 + .20), -.12, 2.5), iron, bevel=.03)
        for z in (.35, 1.1, 2.55, 3.3, 4.05):
            box('band', (.36, 1.0, .10), (sg * (.66 * 1.35 + .20), -.12, z), brass, bevel=.02)
            for y0 in (-.45, -.12, .21):
                rod((sg * .86, y0 - .06, z), (sg * .90, y0 - .06, z), .03, iron, sides=12)
    light('AREA', (-1.5, -3.8, 3.2), (0, 0, 1.3), 190, (.60, .72, 1), 1.4)
    light('AREA', (1.7, -3.4, .9), (0, 0, 1.2), 55, (1, .60, .34), 1.2)
    sparks(260, lambda r: (r.uniform(-2.2, 2.2), r.uniform(-1.5, 3), r.uniform(0, 3.4)), glowing('dust', (1, .5, .2), 2), .0015, .004)
    camera((0, -5.0, .62), (0, 0, 1.36), 50)


def colossus(samples, scale):
    """The Tide Colossus of the Drowned Stairs: it stands in the water below a stair to the moon."""
    scene(samples, scale)
    skin = cracked('deep', (.012, .050, .060), (.050, .19, .20), (.05, .85, .80), glow=.9, scale=4.2, width=.022, rough=.16, deep=.012)
    bronze = worn('bronze', (.42, .27, .13), .35, stain=(.03, .16, .14), scale=6)
    wall = cracked('wall', (.018, .030, .036), (.05, .075, .085), (0, 0, 0), scale=1.1, width=.02, rough=.55)
    for i in range(15):
        box('step', (4.4, .42, .22), (0, 2.6 + .40 * i, .02 + .20 * i), wall, bevel=.02)
    for y in (1.9, 5.0, 8.2):
        wall_arch(2.15 if y < 5 else 1.9, 3.0 if y < 5 else 4.2 if y < 8 else 5.0, y, .5, wall, high=11)
        tube(pointed(2.13 if y < 5 else 1.88, 3.0 if y < 5 else 4.2 if y < 8 else 5.0, y - .04), .08, bronze)
    box('moon', (8, .1, 10), (0, 12, 6), glowing('moon', (.10, .34, .42), .9))
    far(wall)
    halo((0, 11, 5.4), 4.6, (.30, .78, .92), .55)
    halo((0, 2.2, 2.6), 4.0, (.22, .62, .72), .30)
    rays((0, 7.5, 8.4), (0, .9, .2), 1.5, 2.6, (.45, .85, 1), .16)
    air((.030, .115, .135), 6.5, 16, .85)
    water = material('water', (.002, .012, .016), .05, spec=.8)
    nt, b, add, link = nodes(water)
    w, bp, tc = add('ShaderNodeTexNoise'), add('ShaderNodeBump'), add('ShaderNodeTexCoord')
    w.inputs['Scale'].default_value, w.inputs['Detail'].default_value = 2.6, 4
    bp.inputs['Strength'].default_value, bp.inputs['Distance'].default_value = .5, .06
    link(tc.outputs['Object'], w.inputs['Vector'])
    link(w.outputs['Fac'], bp.inputs['Height'])
    link(bp.outputs[0], b.inputs['Normal'])
    box('water', (30, 16, .1), (0, -3.2, .16), water)
    pose = dict(root=(0, 0, -.27), pelvis=(6, 0, 0), spine=(4, 0, 0), neck=(4, 0, 0), head=(4, 0, 0), shrug=6,
                hl=(.42, -.34, .66), hr=(-.42, -.34, .66), el=(1, .2, .1), er=(-1, .2, .1), dl=(-.25, -.5, -1), dr=(.25, -.5, -1), pl=(-.2, .6, -.6), pr=(.2, .6, -.6), curl=26,
                fl=(.46, .02, .06), fr=(-.46, .02, .06), kl=(1, -.8, 0), kr=(-1, -.8, 0), tl=(0, 0, 38), tr=(0, 0, -38))
    o, j = creature('colossus', pose, {'upperarm': 1.5, 'lowerarm': 1.6, 'hand': 1.35, 'clavicle': 1.6, 'spine_03': (1.35, 1, 1.4), 'spine': 1.4, 'pelvis': 1.5, 'thigh': 2.0, 'calf': 2.0, 'foot': 1.5, 'neck': 2.3, 'Head': (.8, .8, .8)},
                    [skin], voxel=.012, plates=.035, rough=.035, size=1.55)
    H = j['Head'] + V(0, -.03, .11)
    skirt(j, .34, .32, .40, bronze, bronze, 13)
    # A bronze mask without a mouth, and a crown of tall fins, like the back of a fish.
    bpy.ops.mesh.primitive_uv_sphere_add(segments=40, ring_count=24, radius=1, location=H)
    m = bpy.context.object
    m.scale = (.175, .205, .235)
    m.data.materials.append(bronze)
    bpy.ops.object.shade_smooth()
    for i in range(-3, 4):
        t0 = math.radians(17 * i)
        h = .46 - .055 * abs(i)
        c = H + V(math.sin(t0) * (.17 + h / 2), .05, math.cos(t0) * (.19 + h / 2))
        box('fin', (.060, .10, h), c, bronze, (0, t0, 0), .022)
    for sg in (-1, 1):
        box('eye', (.024, .03, .15), H + V(sg * .062, -.196, .0), glowing('eye', (.20, 1, .88), 7), (0, sg * -.22, 0))
        s = j[f'upperarm_{"l" if sg > 0 else "r"}']
        for k in range(3):          # shoulder plates, one under the other
            bpy.ops.mesh.primitive_uv_sphere_add(segments=32, ring_count=16, radius=1, location=s + V(sg * (.05 + .055 * k), -.02, .07 - .10 * k))
            p = bpy.context.object
            p.scale = (.215 - .012 * k, .225 - .012 * k, .125)
            p.rotation_euler = (0, sg * .5, 0)
            p.data.materials.append(bronze)
            bpy.ops.object.shade_smooth()
    light('SPOT', (0, 9, 8.5), (0, 0, 1.2), 9000, (.62, .88, 1), .5, spot_size=.7, spot_blend=.6)
    for sg in (-1, 1):
        light('AREA', (sg * 1.9, 1.3, 3.4), (0, -.1, 1.3), 330, (.45, .95, 1), .7)
    light('AREA', (1.4, -3.8, 2.8), (0, 0, 1.3), 190, (1, .74, .50), 1.4)
    light('AREA', (-2.2, -3.2, 1.6), (0, 0, 1.2), 90, (.40, .80, 1), 1.4)
    camera((0, -5.6, .72), (0, 0, 1.40), 50)


def runner(samples, scale):
    """The Ash Runner of the Ember Hall: it burns as it runs, and falls apart behind itself."""
    scene(samples, scale)
    coal = cracked('coal', (.020, .018, .018), (.12, .105, .10), (1, .17, .015), glow=6, scale=6.5, width=.034)
    wall = cracked('wall', (.026, .018, .016), (.07, .05, .045), (0, 0, 0), scale=1.0, width=.02)
    iron = worn('iron', (.12, .10, .10), .45)
    hall(2.3, 2.3, (2.0, 4.6, 7.2, 9.8), wall, iron, slabs('floor', (.050, .034, .028), .22))
    fire = glowing('fire', (1, .22, .03), 3.5)
    box('end', (9, .1, 9), (0, 13, 3.4), glowing('end', (1, .20, .02), .55))
    far(wall)
    halo((0, 12.5, 1.2), 4.6, (1, .30, .04), 1.0)
    halo((0, 12.4, .6), 2.2, (1, .50, .14), 1.3)
    halo((0, 2.4, 1.0), 3.2, (1, .28, .05), .16)
    air((.20, .060, .018), 6.5, 16, .8)
    for y in (3.3, 5.9, 8.5):
        for sg in (-1, 1):
            box('oven', (.1, 1.1, 1.5), (sg * 3.1, y, .95), fire)
            light('AREA', (sg * 2.9, y, 1.1), (0, y - 1.2, .8), 90, (1, .42, .14), 1.0)
    pose = dict(root=(0, 0, .02), pelvis=(16, 0, -8), spine=(10, 0, 14), neck=(-10, 0, -4), head=(-10, 0, -4),
                hl=(.24, -.42, 1.36), hr=(-.40, .34, .98), el=(.8, .1, -1), er=(-.6, .8, .3), dl=(-.2, -.4, 1), dr=(0, .1, -1), pl=(-1, 0, 0), pr=(1, 0, 0), curl=60,
                fl=(.12, .62, .52), fr=(-.12, -.36, .08), kl=(.1, -1, -.6), kr=(-.05, -1, .2), tl=(62, 0, 0), tr=(-8, 0, 0))
    o, j = creature('runner', pose, {'upperarm': .92, 'lowerarm': .88, 'spine': (.92, 1, .9), 'pelvis': .9, 'thigh': .98, 'calf': .9, 'neck': .9, 'Head': (.86, 1, .96)}, [coal], voxel=.0085, plates=.030, rough=.018, size=1.12)
    H = j['Head'] + V(0, -.02, .10)
    box('seam', (.014, .03, .125), H + V(.004, -.112, -.045), glowing('seam', (1, .34, .05), 5), (.22, 0, .06))
    # It loses its edge on the side the wind takes: pieces of coal, then embers, then ash.
    rng = random.Random(7)
    X = np.array([v.co for v in o.evaluated_get(bpy.context.evaluated_depsgraph_get()).data.vertices])
    back = X[(X[:, 1] > np.percentile(X[:, 1], 45))]
    items, hot = [], []
    for _ in range(900):
        p = back[rng.randrange(len(back))]
        t0 = rng.random() ** 1.7
        s = rng.uniform(.006, .034) * (1 - .75 * t0)
        q = (p[0] + 1.5 * t0 + rng.gauss(0, .10) * t0, p[1] + 1.1 * t0, p[2] + .50 * t0 + rng.gauss(0, .15) * t0, s, s * rng.uniform(1, 2.2), s)
        (hot if rng.random() < .38 else items).append(q)
    boxes('ash', items, coal)
    boxes('embers', hot, glowing('ember', (1, .26, .03), 4))
    sparks(420, lambda r: (r.gauss(0, 1.0), r.uniform(-2.2, 5), r.uniform(0, 3.2)), glowing('spark', (1, .32, .05), 6), .0015, .005)
    light('AREA', (0, 5.5, 3.2), (0, 0, 1.0), 800, (1, .48, .18), 2)
    light('AREA', (2.4, .8, 1.8), (0, 0, 1.0), 170, (1, .50, .20), .7)
    light('AREA', (-2.4, .8, 2.2), (0, 0, 1.0), 170, (1, .50, .20), .7)
    light('AREA', (-1.6, -3.4, 2.8), (0, 0, 1.0), 170, (.62, .72, 1), 1.2)
    camera((.62, -4.0, .52), (.10, 0, 1.06), 52)


def robe(center, top, mat, folds=22, seed=2):
    """A long robe that ends on the floor, open to no side."""
    rng = random.Random(seed)
    N, K = 180, 46
    ph = [rng.uniform(0, 6.28) for _ in range(4)]
    v, f = [], []
    for k in range(K):
        t = k / (K - 1)
        z = top * (1 - t)
        r = .20 + .34 * t ** 1.5 + .13 * max(0, t - .86) / .14
        for i in range(N):
            a = 2 * math.pi * i / N
            fold = (math.sin(folds * a + ph[0]) + .6 * math.sin((folds * .5 + 1) * a + ph[1]) + .4 * math.sin(3 * a + ph[2])) * .030 * t ** .8
            v.append((center.x + (r + fold) * math.cos(a) * 1.10, center.y + (r + fold) * math.sin(a) * .85, z))
    for k in range(K - 1):
        for i in range(N):
            f.append((k * N + i, k * N + (i + 1) % N, (k + 1) * N + (i + 1) % N, (k + 1) * N + i))
    return _mesh('robe', np.array(v), np.array([(a, b, c) for a, b, c, d in f] + [(a, c, d) for a, b, c, d in f]), mats=[mat])


def keeper(samples, scale):
    """The Chain Keeper of the Hollow Tower: a robe, a lantern where a face would be, and every chain in its hands."""
    scene(samples, scale)
    cloth = material('cloth', (.050, .044, .075), .85, spec=.2, Sheen_Weight=.5)
    from esf import bump
    bump(cloth, 260, .3, .002, 3)
    iron = worn('iron', (.24, .24, .27), .34)
    brass = worn('brass', BRASS, .28, stain=(.12, .07, .02))
    wall = cracked('wall', (.026, .028, .042), (.065, .068, .092), (0, 0, 0), scale=1.2, width=.018)
    far(wall, iron)
    halo((0, 4.9, 3.6), 5.0, (.40, .50, 1), .50)
    rays((0, .5, 9), (0, .35, .1), .5, 1.7, (.62, .72, 1), .20)
    # The tower: a ring of tall windows, seen from inside.
    n = 12
    for i in range(n + 1):
        t0 = math.pi * i / n
        c = V(4.2 * math.cos(t0), 1.2 + 4.2 * math.sin(t0), 0)
        rod(c, c + V(0, 0, 14), .26, wall)
        if i < n:
            t1 = math.pi * (i + .5) / n
            m = V(4.25 * math.cos(t1), 1.2 + 4.25 * math.sin(t1), 0)
            ang = t1 - math.pi / 2
            for z, h in ((0, 1.6), (4.6, 1.5), (8.6, 6)):
                box('wall', (1.15, .3, h), m + V(0, 0, z + h / 2), wall, (0, 0, ang))
            for z in (1.6, 6.1):
                box('pane', (1.0, .05, 3.0 if z < 3 else 2.5), m * 1.02 + V(0, 0, z + 1.5), glowing('pane', (.26, .38, 1), .28 if abs(i - 5.5) > 1 else .50), (0, 0, ang))
                box('bar', (.05, .10, 3.0), m * .995 + V(0, 0, z + 1.5), iron, (0, 0, ang))
    box('floor', (30, 30, .2), (0, 2, -.1), slabs('floor', (.040, .042, .060), .20))
    for r in (1.25, 1.9, 2.9):
        tube([(r * math.cos(t0), .1 + r * math.sin(t0), .006) for t0 in np.linspace(0, 2 * math.pi, 72, endpoint=False)], .014, brass, True)
    pose = dict(root=(0, 0, .16), pelvis=(0, 0, 0), spine=(-3, 0, 0), neck=(10, 0, 0), head=(12, 0, 0), shrug=8,
                hl=(.50, -.10, 1.98), hr=(-.50, -.10, 1.98), el=(1, .1, -.3), er=(-1, .1, -.3), dl=(-.12, -.1, 1), dr=(.12, -.1, 1), pl=(-.3, -1, 0), pr=(.3, -1, 0), curl=74, thumb=55)
    o, j = creature('keeper', pose, {'upperarm': 1.12, 'lowerarm': 1.05, 'hand': 1.12, 'spine_03': (1.15, 1, 1.15), 'neck': 1.2}, [cloth], voxel=.009, rough=.012, size=1.18, without=('calf', 'foot', 'ball', 'Head'))
    waist = j['pelvis']
    robe(waist, waist.z + .16, cloth)
    rod(waist + V(0, 0, .10), j['spine_03'] + V(0, 0, .12), .215, cloth, sides=48).scale = (1.05, .80, 1)
    rod(waist + V(0, 0, .06), waist + V(0, 0, .13), .235, brass, sides=48).scale = (1.02, .80, 1)
    # Sleeves that have slipped down the lifted arms.
    for sd, sg in (('l', 1), ('r', -1)):
        a, b = j[f'upperarm_{sd}'], j[f'lowerarm_{sd}']
        h = j[f'hand_{sd}']
        c = b.lerp(h, .42)
        pts = [a.lerp(b, t0) for t0 in np.linspace(.1, 1, 7)] + [b.lerp(c, t0) for t0 in np.linspace(.2, 1, 5)]
        ring, v, f = 40, [], []
        for k, q in enumerate(pts):
            d = (pts[min(k + 1, len(pts) - 1)] - pts[max(k - 1, 0)]).normalized()
            x = d.cross(V(0, 1, 0)).normalized()
            y = x.cross(d)
            t0 = k / (len(pts) - 1)
            for i in range(ring):
                u = 2 * math.pi * i / ring
                r = .080 + .075 * t0 ** 1.4 + .012 * math.sin(9 * u + sg) * t0
                sag = V(0, 0, -1) * max(0, -(x * math.cos(u) + y * math.sin(u)).z) * .16 * t0 ** 2
                v.append(q + (x * math.cos(u) + y * math.sin(u)) * r + sag)
        for k in range(len(pts) - 1):
            for i in range(ring):
                p, q, r, s = k * ring + i, k * ring + (i + 1) % ring, (k + 1) * ring + (i + 1) % ring, (k + 1) * ring + i
                f += [(p, q, r), (p, r, s)]
        s = _mesh('sleeve', np.array(v), np.array(f), mats=[cloth])
        s.modifiers.new('thick', 'SOLIDIFY').thickness = .008
    # The hood, and in it a small lantern.
    H = j['Head'] + V(0, -.02, .12)
    ring, rows, v, f = 48, 26, [], []
    for k in range(rows):
        t0 = k / (rows - 1)                      # 0: the opening, 1: the back of the head
        for i in range(ring):
            u = 2 * math.pi * i / ring
            r = (.170 + .030 * math.sin(math.pi * t0)) * (1 - max(0, t0 - .55) / .45 * .96) ** .5
            point = 1 + .30 * max(0, math.sin(u)) ** 6 * (1 - .4 * t0)      # it comes to a point above
            v.append(H + V(math.cos(u) * r * .92, -.20 + .42 * t0 - .05 * math.sin(u) * (1 - t0), math.sin(u) * r * 1.18 * point - (.05 if math.sin(u) < 0 else 0)))
    for k in range(rows - 1):
        for i in range(ring):
            p, q, r, s = k * ring + i, k * ring + (i + 1) % ring, (k + 1) * ring + (i + 1) % ring, (k + 1) * ring + i
            f += [(p, r, q), (p, s, r)]
    s = _mesh('hood', np.array(v), np.array(f), mats=[cloth])
    s.modifiers.new('thick', 'SOLIDIFY').thickness = .012
    for a0 in range(6):
        u = math.pi / 3 * a0
        rod(H + V(.075 * math.cos(u), -.10 + .075 * math.sin(u), -.10), H + V(.055 * math.cos(u), -.10 + .055 * math.sin(u), .10), .005, brass)
    for z, r in ((-.10, .085), (.10, .062)):
        rod(H + V(0, -.10, z - .008), H + V(0, -.10, z + .008), r, brass, sides=6)
    bpy.ops.mesh.primitive_uv_sphere_add(segments=20, ring_count=12, radius=.034, location=H + V(0, -.10, -.01))
    bpy.context.object.scale = (.75, .75, 1.5)
    bpy.context.object.data.materials.append(glowing('flame', (1, .46, .10), 9))
    light('POINT', H + V(0, -.17, 0), None, 7, (1, .55, .20), .04)
    # A short mantle over the shoulders joins the hood and the robe.
    ring, rows, v, f = 120, 22, [], []
    N0 = j['neck_01']
    for k in range(rows):
        t0 = k / (rows - 1)
        for i in range(ring):
            u = 2 * math.pi * i / ring
            fold = .014 * t0 * math.sin(17 * u) + .010 * t0 * math.sin(7 * u + 1)
            r0 = .10 + .20 * math.sin(math.pi / 2 * min(1, t0 * 1.5)) + fold
            v.append(N0 + V(math.cos(u) * r0 * 1.18, math.sin(u) * r0 * .92, .13 - .10 * t0 - .30 * t0 ** 2.2 - .05 * t0 * math.cos(4 * u)))
    for k in range(rows - 1):
        for i in range(ring):
            p, q, r, s = k * ring + i, k * ring + (i + 1) % ring, (k + 1) * ring + (i + 1) % ring, (k + 1) * ring + i
            f += [(p, r, q), (p, s, r)]
    s = _mesh('mantle', np.array(v), np.array(f), mats=[cloth])
    s.modifiers.new('thick', 'SOLIDIFY').thickness = .010
    # A mantle of small keys, and the chains: two in the hands, many around.
    for i in range(-5, 6):
        u = math.radians(15 * i)
        c = j['spine_03'] + V(.255 * math.sin(u), -.17 * math.cos(u) - .03, .12 - .05 * math.cos(u))
        rod(c, c + V(0, -.01, -.10 - .03 * math.cos(u)), .006, brass, sides=8)
        box('bit', (.026, .008, .022), c + V(.012, -.012, -.095 - .03 * math.cos(u)), brass)
        tube([(c.x + .017 * math.cos(q), c.y, c.z + .017 + .017 * math.sin(q)) for q in np.linspace(0, 6.28, 14, endpoint=False)], .0045, brass, True)
    for sd, sg in (('l', 1), ('r', -1)):
        h = j[f'hand_{sd}'].lerp(j[f'middle_01_{sd}'], .8) + V(0, -.03, 0)
        chain([h + V(sg * 1.3, 1.6, 7.5), h + V(sg * .02, .02, .05)], .085, iron)
        low = [h + V(sg * .02, -.01, -.03), h + V(sg * .10, -.10, -.9), V(sg * .86, -.30, .30), V(sg * 1.05, -.42, .05), V(sg * 1.6, -.8, .04), V(sg * 2.6, -.6, .04)]
        chain(low, .085, iron)
        for x, y, z in ((1.35, 1.0, 1.3), (1.9, 1.7, .5), (2.4, .5, 2.0), (1.0, 2.6, 2.4), (2.9, 2.2, 1.0), (.55, 3.3, 3.0)):
            chain([V(sg * x, y, 9), V(sg * x, y, z)], .075, iron)
    air((.035, .044, .085), 7, 15, .75)
    light('SPOT', (0, 1.6, 10), (0, 0, .8), 5200, (.72, .80, 1), .4, spot_size=.55, spot_blend=.7)
    for sg in (-1, 1):
        light('AREA', (sg * 2.2, 1.7, 3.6), (0, 0, 1.4), 330, (.50, .62, 1), .8)
    light('AREA', (-1.6, -4.0, 3.2), (0, 0, 1.4), 170, (.72, .78, 1), 1.6)
    camera((0, -5.4, .70), (0, 0, 1.46), 50)


ALL = dict(warden=warden, colossus=colossus, runner=runner, keeper=keeper)
if __name__ == '__main__':
    args = sys.argv[sys.argv.index('--') + 1:]
    for name in args[1].split(',') if len(args) > 1 else ALL:
        ALL[name](int(args[3]) if len(args) > 3 else 64, int(args[2]) if len(args) > 2 else 100)
        still(os.path.abspath(args[0]) + f'/{name}.png')
        print('DONE', name, flush=True)
