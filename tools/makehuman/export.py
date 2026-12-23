import bpy, sys, os, math
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'build.py')).read().split("def render(path):")[0].replace("out = sys.argv[1]; preview = len(sys.argv) > 2", "out = sys.argv[1]; preview = len(sys.argv) > 2"))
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

for sex, m in BODIES.items():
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
        if s.material: s.material.name = "MI_Eyes"
    bpy.ops.object.select_all(action='DESELECT')
    for o in [root, body, eyes]: o.select_set(True)
    bpy.context.view_layer.objects.active = root
    glb = os.path.join(out, f"real_{sex}.glb")
    bpy.ops.export_scene.gltf(filepath=glb, export_format='GLB', use_selection=True, export_yup=True,
                              export_skins=True, export_animations=False, export_morph=False,
                              export_image_format='JPEG', export_jpeg_quality=85, export_apply=False)
    print("GLB", glb, os.path.getsize(glb))
    if preview: preview_render(os.path.join(out, f"look_{sex}.png"), sex)
