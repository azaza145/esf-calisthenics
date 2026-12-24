# Realistic athlete bodies (MakeHuman CC0, built with MPFB 2)

These scripts generate `core/avatar3d/src/main/assets/athlete/real_{male,female}.glb`, plus their
`_skin.jpg` and `_mask.png`. They run headless with Blender as a Python module, so no Blender UI or desktop is needed.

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
