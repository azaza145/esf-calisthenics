#!/bin/bash
# Draws the pictures of the ready-made athletes (LookEngine.gallery) with Filament in a headless browser.
#   gallery.sh <folder with glb, png and txt from MakeAthletes.kt> <ids: -203,-207,...,202,...>   (minus = woman)
# Next to this script: filament.js and filament.wasm (npm pack filament@1.53.4), gl-matrix-min.js as glm.js, and
# neutral_ibl.ktx from the SceneView 2.3.0 aar (assets/environments/neutral).
set -e
cd "$(dirname "$0")"; mkdir -p glb shots
python3 embed.py "$1" glb/ "$2"
women=$(ls glb/-*.glb); men=$(ls glb/[0-9]*.glb)
node shot.js shots/ 480 600 12 0.28,1.53,1.5 0,1.47,0.02 $women
node shot.js shots/ 480 600 12 0.28,1.66,1.5 0,1.60,0.02 $men
python3 - <<'P'
import glob, os
from PIL import Image
for f in glob.glob("shots/*.png"):
    n = os.path.basename(f)[:-4]
    name = "w" + n[1:] if n[0] == "-" else "m" + n
    Image.open(f).convert("RGB").crop((0, 20, 464, 594)).resize((252, 312), Image.LANCZOS).save(
        f"../../../../core/designsystem/src/main/assets/gallery/{name}.webp", quality=82, method=6)
P
