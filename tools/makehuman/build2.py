import bpy, addon_utils, sys, importlib, os, json, math
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'build.py')).read().split("def render(path):")[0].replace("out = sys.argv[1]; preview = len(sys.argv) > 2", "out = sys.argv[1]; preview = False"))
RES = 1024
for sex, m in BODIES.items():
    root, body = build(sex, m)
    eyes = [o for o in bpy.data.objects if o.type == 'MESH' and o is not body][0]
    me = body.data
    print("uv layers", [u.name for u in me.uv_layers], "mats", [s.material.name if s.material else None for s in body.material_slots], "eye mats", [s.material.name if s.material else None for s in eyes.material_slots])
    # Bone heads in world space (z up, metres).
    arm = root
    bones = {b.name: list(arm.matrix_world @ b.head_local) for b in arm.data.bones}
    # Dominant bone per vertex.
    gname = {g.index: g.name for g in body.vertex_groups}
    dom = []
    for v in me.vertices:
        best = max(((g.weight, gname[g.group]) for g in v.groups if gname[g.group] in bones), default=(0, ""))
        dom.append(best[1])
    mw = body.matrix_world
    verts = [list(mw @ v.co) for v in me.vertices]
    uv = me.uv_layers.active.data
    polys = [[(l, me.loops[l].vertex_index) for l in p.loop_indices] for p in me.polygons]
    data = dict(bones=bones, dom=dom, verts=verts,
                polys=[[[uv[l].uv[0], uv[l].uv[1], vi] for l, vi in p] for p in polys],
                eyes=[list(eyes.matrix_world @ v.co) for v in eyes.data.vertices][::10])
    json.dump(data, open(os.path.join(out, f"{sex}_mesh.json"), "w"))
    # Bake ambient occlusion into the body UVs (muscle definition and contact shading).
    scn = bpy.context.scene; scn.render.engine = "CYCLES"; scn.cycles.device = "CPU"; scn.cycles.samples = 48
    img = bpy.data.images.new(f"ao_{sex}", RES, RES)
    mat = bpy.data.materials.new("bake"); mat.use_nodes = True
    n = mat.node_tree.nodes.new("ShaderNodeTexImage"); n.image = img; mat.node_tree.nodes.active = n
    body.data.materials.clear(); body.data.materials.append(mat)
    bpy.ops.object.select_all(action='DESELECT'); body.select_set(True); bpy.context.view_layer.objects.active = body
    scn.render.bake.margin = 8
    bpy.ops.object.bake(type='AO')
    img.filepath_raw = os.path.join(out, f"{sex}_ao.png"); img.file_format = 'PNG'; img.save()
    print("baked", sex)
