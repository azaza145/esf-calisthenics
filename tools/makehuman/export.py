import bpy, sys, os, math
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'build.py')).read().split("def render(path):")[0].replace("out = sys.argv[1]; preview = len(sys.argv) > 2", "out = sys.argv[1]; preview = len(sys.argv) > 2"))
import bmesh, numpy as np
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'morphs.py')).read())
def add_hair_shell(body, sex):
    """Short-hair volume: the scalp faces duplicated and pushed out along their normals, thinning to nothing at
    the hairline. It shares the body material, UVs and skin weights, so it is tinted and posed with the head."""
    hm = np.load(os.path.join(out, f"{sex}_hair.npy")); R = hm.shape[0]
    me = body.data; bm = bmesh.new(); bm.from_mesh(me)
    uv = bm.loops.layers.uv.active
    def h(l):
        u, v = l[uv].uv; return float(hm[min(R - 1, max(0, int((1 - v) * R))), min(R - 1, max(0, int(u * R)))])
    faces = [f for f in bm.faces if sum(h(l) for l in f.loops) / len(f.loops) > 0.02]
    vw = {}
    for f in faces:
        for l in f.loops: vw[l.vert] = max(vw.get(l.vert, 0), h(l))
    ret = bmesh.ops.duplicate(bm, geom=faces)
    vmap = ret["vert_map"]
    bm.normal_update()
    for v0, w in vw.items():
        v1 = vmap[v0]
        v1.co = v1.co + v0.normal * (0.011 * min(1.0, w) ** 2)
    bm.verts.index_update()
    source = {vmap[v].index: v.index for v in vw}
    bm.to_mesh(me); bm.free(); me.update()
    print("hair shell faces", len(faces))
    return source

def preview_render(path, sex):
    scn = bpy.context.scene; scn.render.engine = "CYCLES"; scn.cycles.samples = 32; scn.cycles.device = "CPU"
    scn.render.resolution_x = 1000; scn.render.resolution_y = 900
    cams = []
    world = bpy.data.worlds.new("w"); scn.world = world; world.use_nodes = True
    world.node_tree.nodes["Background"].inputs[0].default_value = (0.35, 0.35, 0.4, 1); world.node_tree.nodes["Background"].inputs[1].default_value = 0.6
    sun = bpy.data.objects.new("sun", bpy.data.lights.new("sun", "SUN")); sun.data.energy = 3.5
    sun.rotation_euler = (math.radians(50), math.radians(-20), math.radians(-25)); scn.collection.objects.link(sun)
    ez = max(v.co.z for v in [o for o in bpy.data.objects if o.name.endswith("low-poly_export")][0].data.vertices) - 0.01
    for name, loc, lens, z in [("full", (0, -5.2, 0.95), 50, 0.95), ("face", (0, -1.0, ez), 85, ez), ("side", (-0.9, -0.55, ez), 85, ez)]:
        cam = bpy.data.objects.new(name, bpy.data.cameras.new(name)); scn.collection.objects.link(cam)
        cam.location = loc; cam.rotation_euler = (math.radians(90), 0, math.radians(-58) if name == "side" else 0); cam.data.lens = lens
        scn.camera = cam; scn.render.filepath = path.replace(".png", f"_{name}.png"); bpy.ops.render.render(write_still=True)

ONLY = os.environ.get("SEX")  # build one body, e.g. to run both side by side
for sex, m in BODIES.items():
    if ONLY and sex != ONLY: continue
    offsets = shape_offsets(sex, m)
    root, body = build(sex, m)
    eyes = [o for o in bpy.data.objects if o.type == 'MESH' and o is not body][0]
    title = "Male" if sex == "male" else "Female"
    img = bpy.data.images.load(os.path.join(out, f"real_{sex}_skin.jpg"))
    mat = bpy.data.materials.new(f"MI_Superhero_{title}"); mat.use_nodes = True
    nt = mat.node_tree; bsdf = nt.nodes["Principled BSDF"]
    t = nt.nodes.new("ShaderNodeTexImage"); t.image = img
    nt.links.new(t.outputs["Color"], bsdf.inputs["Base Color"])
    bsdf.inputs["Roughness"].default_value = 0.6
    body.data.materials.clear(); body.data.materials.append(mat)
    for s in eyes.material_slots:
        if s.material:
            s.material.name = "MI_Eyes"
            if hasattr(s.material, "blend_method"): s.material.blend_method = 'OPAQUE'
            if hasattr(s.material, "surface_render_method"): s.material.surface_render_method = 'DITHERED'
            # Opaque iris: drop any alpha link so the eye colour shows fully.
            nt2 = s.material.node_tree
            if nt2:
                for l in list(nt2.links):
                    if l.to_socket.name == "Alpha": nt2.links.remove(l)
                for nd in nt2.nodes:
                    if nd.type == "BSDF_PRINCIPLED": nd.inputs["Alpha"].default_value = 1.0
    # Richer iris: boost the eye texture's saturation and contrast (the stock brown reads grey on phones).
    for s in eyes.material_slots:
        for nd in (s.material.node_tree.nodes if s.material and s.material.node_tree else []):
            if nd.type == "TEX_IMAGE" and nd.image:
                px = np.array(nd.image.pixels[:], np.float32).reshape(-1, 4)
                g = px[:, :3].mean(1, keepdims=True)
                px[:, :3] = np.clip((g + (px[:, :3] - g) * 1.15 - 0.5) * 1.2 + 0.46, 0, 1) * np.array([0.92, 0.95, 1.0], np.float32)
                nd.image.pixels[:] = px.ravel().tolist(); nd.image.update(); nd.image.pack()
    source = add_hair_shell(body, sex)
    add_shape_keys(body, {k: v[0] for k, v in offsets.items()}, source)
    add_shape_keys(eyes, {k: v[1] for k, v in offsets.items()})
    bpy.ops.object.select_all(action='DESELECT')
    for o in [root, body, eyes]: o.select_set(True)
    bpy.context.view_layer.objects.active = root
    glb = os.path.join(out, f"real_{sex}.glb")
    bpy.ops.export_scene.gltf(filepath=glb, export_format='GLB', use_selection=True, export_yup=True,
                              export_skins=True, export_animations=False, export_morph=True, export_morph_normal=True, export_try_sparse_sk=False,
                              export_image_format='JPEG', export_jpeg_quality=85, export_apply=False)
    print("GLB", glb, os.path.getsize(glb))
    if preview: preview_render(os.path.join(out, f"look_{sex}.png"), sex)
