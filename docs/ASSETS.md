# Assets and licences

| Asset | Source | Licence |
|---|---|---|
| Lifelike athlete bodies (male + female, 65-joint humanoid rig) and hairstyles (buzzed ×2, parted, long, buns, beard) | Quaternius, "Universal Base Characters" — Standard (free) version, file `Universal Base Characters[Standard].zip` (122 MB). Page: https://quaternius.com/packs/universalbasecharacters.html, downloaded from the official itch.io page https://quaternius.itch.io/universal-base-characters on 2026-12-22 | CC0 1.0 Universal (public domain), per `License_Standard.txt` in the zip and the pack page |
| Repacked game assets in `core/avatar3d/src/main/assets/athlete/` (2.9 MB) | Made from the pack above: GLB with only position/normal/UV/skin data, textures resized to 1024/512 px JPEG; skin + cloth mask derived from the body textures | CC0 (derived) |
| Fallback figure, props, podium, crowns | Generated in code from primitives (`core/avatar3d/Avatar3D.kt`) | Project's own |
| Image-based lighting `environments/neutral/neutral_ibl.ktx`, bundled materials | Shipped inside `io.github.sceneview:sceneview:2.3.0` | Apache-2.0 |
| Rendering engine | Google Filament (via SceneView) | Apache-2.0 |
| Pictures of the four opponents of the Gates `core/designsystem/src/main/res/drawable-nodpi/gate_*.webp` | Drawn for this project with Blender 5.2.6 by `tools/gates/bosses.py`: original creatures, shaped from our own athlete body (made with MakeHuman, CC0, see below). No picture, model or texture of anyone else | Project's own |
| Launcher icon and splash logo | Vector drawn for this project (`app/src/main/res/drawable/ic_logo_fg.xml`, `ic_splash_logo.xml`) | Project's own |
| Icons in UI | Material Icons (Compose) | Apache-2.0 |
| Pose model `feature/assessment/src/main/assets/pose/pose_landmarker_lite.task` (5,777,746 bytes; BlazePose detector + 33-landmark model, float16) | Google MediaPipe, downloaded on 2026-12-22 from https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_lite/float16/latest/pose_landmarker_lite.task (model card: https://ai.google.dev/edge/mediapipe/solutions/vision/pose_landmarker) | Apache-2.0 |
| On-device pose tracking library | `com.google.mediapipe:tasks-vision:0.10.29` (Google Maven) | Apache-2.0 |
| Camera pipeline | AndroidX CameraX 1.4.2 (`camera-camera2`, `camera-lifecycle`, `camera-view`) | Apache-2.0 |
| World map | `org.maplibre.gl:android-sdk-opengl:13.7.1` (Maven Central); map style and tiles from https://openfreemap.org, parks in `app/src/main/assets/parks.bin`, a database made from OpenStreetMap by `tools/parks/parks.py` and offered under the ODbL too | Library: BSD-2-Clause. Data: ODbL, © OpenStreetMap contributors, © OpenMapTiles, credited on the map |
| City list | `app/src/main/assets/cities.bin`, made by `tools/cities/cities.py` from [GeoNames](https://www.geonames.org) (cities of 5,000 people or more), as packed by geonamescache 3.0.2 (PyPI); shortened | Data: CC BY 4.0, credited on the map. Package: MIT |
| 3D muscles `core/avatar3d/src/main/assets/anatomy/` (`muscles.bin`, `front.png`, `back.png`), made by `tools/anatomy/` | **BodyParts3D, © The Database Center for Life Science licensed under CC Attribution 4.0 International** (https://dbarchive.biosciencedbc.jp/en/bodyparts3d/lic.html), from the copy at https://github.com/Kevin-Mattheus-Moerman/BodyParts3D, downloaded on 2026-12-26. Changed: joined into 102 muscles, simplified, cut, light and fibres added | CC BY 4.0, credited in the app under the list of muscles. Our files under the same terms |
| Muscle shaders `muscles.vert`, `muscles.frag` and their renderer | Written for this project | Project's own |
| Challenge demo silhouettes, Touch-to-Score visuals, beeps | Drawn / generated in code (`ChallengePictograms`, `ChallengeGate`, Android `ToneGenerator`) | Project's own |

| Anime cel-shading, ink-outline and ki-aura materials `core/avatar3d/src/main/assets/materials/*.filamat` | Written for this project (`core/avatar3d/materials/*.mat`), compiled with Filament `matc` 1.56.0 (same Filament version as SceneView 2.3.0). `matc.exe` came from the official release archive https://github.com/google/filament/releases/download/v1.56.0/filament-v1.56.0-windows.tgz (564 MB, streamed on 2026-12-22; only `bin/matc.exe` + LICENSE kept in `C:\Users\HP\AndroidStudioProjects\tools-filament-1.56.0`, outside the repo) | Shaders: project's own; matc: Apache-2.0 |
| Anime faces (3D texture + 2D portrait), hair, archetype colours, share card art | Drawn procedurally in code (`AnimeFace.kt`, `AnimePortrait.kt`, `ShareCard.kt`): original characters, not based on any existing anime or manga | Project's own |
| Purchases | `com.android.billingclient:billing-ktx:9.2.1` (Google Maven) | Android SDK licence (Google Play Billing) |
| Rewarded video + consent | `com.google.android.gms:play-services-ads:25.6.0`, `com.google.android.ump:user-messaging-platform:4.0.0` (Google Maven) | Android SDK licence (Google Mobile Ads) |
| 9:16 share clip encoding | `androidx.media3:media3-transformer/effect/common:1.11.2` | Apache-2.0 |
| Multiplatform file I/O | `com.squareup.okio:okio:3.18.2` (Maven Central) | Apache-2.0 |
| Toolchain (v8) | AGP 8.13.2, Gradle 8.14.3, Kotlin 2.3.21 (needed by AdMob 25.6, built with Kotlin 2.4 metadata), Compose BOM 2025.10.01 (Material 3 1.4), Kotlin Multiplatform plugin | Apache-2.0 |

Material 3 "Expressive" theme APIs are still internal in Material 3 1.4. They are public from 1.5, which needs compileSdk 37 and AGP 9.1. So v8 uses the standard Material 3 theme with the new brand palette; Expressive is a later upgrade.

The original zip stays in the owner's Downloads folder; only the repacked files above ship in the app.
Repacking script: `tools/packglb.py` (drops unused vertex channels, re-encodes textures).


## Realistic athlete bodies (MakeHuman, CC0)

- **Files:** `core/avatar3d/src/main/assets/athlete/look/` (parts, skins, hair, eyes) and `core/designsystem/src/main/assets/gallery/` (pictures of ready-made athletes)
- **Made from:** the MakeHuman base mesh, body/face targets, game-engine rig and region masks bundled with MPFB 2 (https://github.com/makehumancommunity/mpfb2, `src/mpfb/data`, LICENSE.ASSETS.md: **CC0 1.0**), and the MakeHuman low-poly eye mesh and brown eye texture (https://github.com/makehumancommunity/makehuman, `makehuman/data/eyes`, **CC0**).
- **Tools (not shipped):** Blender 5.3 `bpy` from PyPI (GPL) and MPFB 2 code (GPL). Only their output is in the app. CC0 output has no licence obligations.
- **Our work:** the athletic body settings, baked ambient occlusion, painted skin details, brows, short hair and sports-wear mask (`tools/makehuman/`).
- **Downloaded:** 2026-12-23, approved by ANWAR in chat ("use blender resources").
- **MakeHuman system assets pack** (`makehuman_system_assets_cc0`, files.makehumancommunity.org, **CC0**, 267 MB, 2026-12-24): photo skins, hair, eyebrows, eyelashes, eye textures, and the shape of one pair of shoes. Its shoe textures and suit T-shirts show brand logos and are not used.
- **Clothes** (tank tops, T-shirt, hoodies, jacket, shorts, joggers, leggings, skirt, headband, headscarf): made for this project from the body surface (`tools/makehuman/looks/clothes.py`). Project's own.
- **Looked at and not used** (2026-12-24, sent by ANWAR): Humanoit (Unreal Engine terms on its characters), Mesh2Hair (single strands are too heavy for a phone), charbaby (built on the same MakeHuman base).

## Exercise movements

- **Movements:** computed in code (`MoveMotion.kt`) from the app's own drawn guides (`MoveGuides.kt`). No recorded or downloaded motion.
- **Finger positions around a bar:** the bend angles of the "Rail" clip of Handcraft by Kevin Ngo, **MIT licence** (keep this credit). Only these 30 numbers are used, no model and no code.

## Welcome music and voices

The four welcome themes (`app/src/main/assets/music`) are original and computed by `tools/welcome/music.py`, without samples. The welcome voices (`app/src/main/assets/voice`) are made by `tools/welcome/voices.py` with [Kokoro-82M](https://huggingface.co/hexgrad/Kokoro-82M), Apache 2.0: synthetic voices, not recordings of a person.
