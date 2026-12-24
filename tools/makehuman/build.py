"""Builds realistic athlete bodies from MakeHuman CC0 assets with MPFB 2 (headless Blender).
Usage: python build.py <out_dir> [preview]"""
import bpy, addon_utils, sys, importlib, os, math
out = sys.argv[1]; preview = len(sys.argv) > 2
os.makedirs(out, exist_ok=True)
addon_utils.enable("bl_ext.user_default.mpfb", default_set=True)
def imp(name, key):
    for m in list(sys.modules):
        if m.endswith(name): return getattr(importlib.import_module(m), key)
    raise ValueError(name)
HumanService = imp("mpfb.services.humanservice", "HumanService")
TargetService = imp("mpfb.services.targetservice", "TargetService")
HOP = imp("mpfb.entities.objectproperties", "HumanObjectProperties")
ExportService = imp("mpfb.services.exportservice", "ExportService")
ObjectService = imp("mpfb.services.objectservice", "ObjectService")

EYES = os.path.join(os.environ.get("MH_DATA", "makehuman/makehuman/data"), "eyes/low-poly/low-poly.mhclo")
BODIES = {
    # Lean, muscular calisthenics builds; neutral ethnicity mix (skin tone is set in the app).
    "male":   dict(gender=1.0, age=0.45, muscle=1.0, weight=0.55, height=0.55, proportions=1.0, african=0.34, asian=0.33, caucasian=0.33),
    "female": dict(gender=0.0, age=0.45, muscle=0.95, weight=0.5, height=0.5, proportions=1.0, cupsize=0.45, firmness=0.85, african=0.34, asian=0.33, caucasian=0.33),
}

def clear():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    addon_utils.enable("bl_ext.user_default.mpfb", default_set=True)

def build(sex, macros, definition=1.0, extra=()):
    """[definition] scales the calisthenics muscle targets; [extra] adds (target, weight) pairs. See morphs.py."""
    global HumanService
    clear()
    h = HumanService.create_human()
    for k, v in macros.items(): HOP.set_value(k, v, entity_reference=h)
    TargetService.reapply_macro_details(h)
    # Calisthenics definition (chest, lats, V-taper, abs, arms, legs) and a focused, confident face.
    T = os.path.join(os.path.dirname(TargetService.__module__ and sys.modules[TargetService.__module__].__file__), "..", "data", "targets")
    k = 1.0 if sex == "male" else 0.65
    athletic = [("torso/torso-muscle-pectoral-incr", 0.9 * k), ("torso/torso-muscle-dorsi-incr", 0.8 * k),
                   ("torso/torso-vshape-incr", 0.7 * k), ("stomach/stomach-tone-incr", 1.0),
                   ("arms/l-upperarm-muscle-incr", 0.8 * k), ("arms/r-upperarm-muscle-incr", 0.8 * k),
                   ("arms/l-upperarm-shoulder-muscle-incr", 0.9 * k), ("arms/r-upperarm-shoulder-muscle-incr", 0.9 * k),
                   ("arms/l-lowerarm-muscle-incr", 0.6 * k), ("arms/r-lowerarm-muscle-incr", 0.6 * k),
                   ("legs/l-upperleg-muscle-incr", 0.6 * k), ("legs/r-upperleg-muscle-incr", 0.6 * k),
                   ("legs/l-lowerleg-muscle-incr", 0.6 * k), ("legs/r-lowerleg-muscle-incr", 0.6 * k)]
    face = [("expression/units/caucasian/mouth-corner-puller", 0.3), ("expression/units/caucasian/mouth-compression", 0.35),
                   ("expression/units/caucasian/eyebrows-left-down", 0.25), ("expression/units/caucasian/eyebrows-right-down", 0.25),
                   ("expression/units/caucasian/eye-left-opened-up", 0.25), ("expression/units/caucasian/eye-right-opened-up", 0.25)]
    for rel, w in [(t, w * definition) for t, w in athletic] + face + list(extra):
        if w <= 0: continue
        TargetService.load_target(h, os.path.abspath(os.path.join(T, rel + ".target.gz")), weight=w)
    rig = HumanService.add_builtin_rig(h, "game_engine")
    try:
        HumanService.add_mhclo_asset(EYES, h, asset_type="Eyes", material_type="GAMEENGINE")
    except Exception as e:
        print("EYES failed", e)
    root = ExportService.create_character_copy(h, name_suffix="_export")
    body = ObjectService.find_object_of_type_amongst_nearest_relatives(root, "Basemesh")
    ExportService.bake_modifiers_remove_helpers(body, bake_masks=True, bake_subdiv=False, remove_helpers=True, also_proxy=True)
    # Bake the body-shape targets (shape keys) into the mesh, so the exported vertices are the athletic body.
    for o in [root] + list(ObjectService.get_list_of_children(root)):
        if o.type == 'MESH' and o.data.shape_keys:
            bpy.ops.object.select_all(action='DESELECT'); o.select_set(True); bpy.context.view_layer.objects.active = o
            bpy.ops.object.shape_key_remove(all=True, apply_mix=True)
    # Delete the originals; keep the export copy.
    keep = {root} | set(ObjectService.get_list_of_children(root))
    for o in list(bpy.data.objects):
        if o not in keep: bpy.data.objects.remove(o, do_unlink=True)
    for b in root.data.bones:
        if b.name == "head": b.name = "Head"
        if b.name == "Root": b.name = "root"
    print(sex, "verts", len(body.data.vertices), "faces", len(body.data.polygons), "objs", [o.name for o in keep])
    return root, body

def render(path):
    scn = bpy.context.scene
    scn.render.engine = "BLENDER_EEVEE" if "BLENDER_EEVEE" in [e.identifier for e in bpy.types.RenderSettings.bl_rna.properties['engine'].enum_items] else "CYCLES"
    scn.render.engine = "CYCLES"; scn.cycles.samples = 24; scn.cycles.device = "CPU"
    scn.render.resolution_x = 640; scn.render.resolution_y = 900
    cam = bpy.data.objects.new("cam", bpy.data.cameras.new("cam")); scn.collection.objects.link(cam)
    cam.location = (0, -4.2, 1.0); cam.rotation_euler = (math.radians(88), 0, 0); cam.data.lens = 50
    scn.camera = cam
    for loc, e in [((2, -3, 4), 900), ((-3, -2, 2), 300), ((0, 3, 3), 600)]:
        l = bpy.data.objects.new("l", bpy.data.lights.new("l", "AREA")); l.data.energy = e; l.data.size = 3
        l.location = loc; scn.collection.objects.link(l)
        d = (-loc[0], -loc[1], 1 - loc[2]); l.rotation_euler = (0, 0, 0)
        c = l.constraints.new("TRACK_TO"); c.target = cam if False else None
    world = bpy.data.worlds.new("w"); scn.world = world; world.color = (0.05, 0.05, 0.07)
    scn.render.filepath = path; bpy.ops.render.render(write_still=True)

for sex, m in BODIES.items():
    root, body = build(sex, m)
    if preview:
        # Point lights at the body.
        render(os.path.join(out, f"preview_{sex}.png"))
