# Realistic athlete bodies (MakeHuman CC0, built with MPFB 2)

These scripts made the first realistic athletes, `real_{male,female}.glb` with their `_skin.jpg` and `_mask.png` (last in
the app at commit 7493c83). The app now builds each athlete from parts, see "Varied athletes" below; its skeleton is still the one of these files. They run headless with Blender as a Python module, so no Blender UI or desktop is needed.

| Step | Script | Output |
|------|--------|--------|
| 1 | `build2.py <out>` | mesh data JSON and baked ambient-occlusion map for each body |
| 2 | `tex.py <out>` | skin texture (brows, lips, nails, short hair, fabric) and mask (white = cloth, green = hair) |
| 3 | `export.py <out> [preview]` | rigged GLB with the game-engine skeleton (Unreal-style bone names), plus optional Cycles previews |

Setup:

```
uv venv -p 3.13 .venv && uv pip install -p .venv bpy          # Blender 5.3 as a module
git clone https://github.com/makehumancommunity/mpfb2          # MPFB 2 (GPL tool, not shipped)
git clone --filter=blob:none --sparse https://github.com/makehumancommunity/makehuman && \
  (cd makehuman && git sparse-checkout set makehuman/data/eyes) # CC0 eye mesh and texture
cp -r mpfb2/src/mpfb ~/.config/blender/5.3/extensions/user_default/mpfb
export MPFB_SRC=$PWD/mpfb2/src MH_DATA=$PWD/makehuman/makehuman/data
.venv/bin/python build2.py out && python3 tex.py out && .venv/bin/python export.py out preview
```

`export.py` also builds the age and weight morph targets (`morphs.py`) and writes them into the GLB in a fixed order:
heavy, light, soft, old. `SEX=male` builds one body, so both can run side by side (about 40 s each).
The app mixes them in `BodyShape` (core/domain).

Body shapes (gender, muscle, weight, proportions) are in `BODIES` in `build.py`.
The app recolours the texture at runtime: the athlete's skin tone, the outfit colour on cloth and the hair colour on hair.

## Varied athletes (`looks/`)

`core/avatar3d/src/main/assets/athlete/look/` holds what an athlete can be made of. The app puts one together in memory:
`LookEngine` turns a number into a look, `AthleteAssembler` writes the GLB, `SkinPainter` paints the skin (all in core/domain, tested on the JVM).

| Step | Script | Output |
|------|--------|--------|
| 1 | `shapes.py` | body, age and weight shapes and 17 face shapes as MakeHuman targets |
| 2 | `posmap.py` | where each pixel of the skin picture lies on the body |
| 3 | `clothes.py <sex>` | 20 garments cut out of the body surface and draped: tops, bottoms, headband, headscarf, shoes |
| 4 | `pack.py <sex>` | `parts_<sex>.bin`, skins, hair and beard masks, hair, brows, lashes, eyes; ends with `face.py`: the close-up of the face with pores and shine |
| check | `glbshow.py` | Blender pictures of finished athletes, standing or in a skill |
| check | `preview/` | the same athletes in Filament (the app's engine) in a headless browser; `gallery.sh` draws the pictures of the ready-made athletes |

The scripts work in `/tmp/mh` (results of `build2.py` in `/tmp/mh/run`, `real_<sex>.glb` in `/tmp/mh/base`) with the
MakeHuman system assets pack unzipped in `/tmp/mhpack/d`. `preview/MakeAthletes.kt` runs against the compiled core/model and core/domain.
Don't use the pack's shoe textures or suit T-shirts: they show brand logos. Only the shape of `shoes05` is used, with our own colours.

After a change to `LookEngine.random` or `face`, `V22LookTest` says that the gallery pictures must be drawn again.
