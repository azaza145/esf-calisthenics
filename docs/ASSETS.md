# Assets and licences

| Asset | Source | Licence |
|---|---|---|
| Lifelike athlete bodies (male + female, 65-joint humanoid rig) and hairstyles (buzzed ×2, parted, long, buns, beard) | Quaternius, "Universal Base Characters" — Standard (free) version, file `Universal Base Characters[Standard].zip` (122 MB). Page: https://quaternius.com/packs/universalbasecharacters.html, downloaded from the official itch.io page https://quaternius.itch.io/universal-base-characters on 2026-12-22 | CC0 1.0 Universal (public domain), per `License_Standard.txt` in the zip and the pack page |
| Repacked game assets in `core/avatar3d/src/main/assets/athlete/` (2.9 MB) | Made from the pack above: GLB with only position/normal/UV/skin data, textures resized to 1024/512 px JPEG; skin + cloth mask derived from the body textures | CC0 (derived) |
| Fallback figure, props, podium, crowns | Generated in code from primitives (`core/avatar3d/Avatar3D.kt`) | Project's own |
| Image-based lighting `environments/neutral/neutral_ibl.ktx`, bundled materials | Shipped inside `io.github.sceneview:sceneview:2.3.0` | Apache-2.0 |
| Rendering engine | Google Filament (via SceneView) | Apache-2.0 |
| Launcher icon and splash logo | Vector drawn for this project (`app/src/main/res/drawable/ic_logo_fg.xml`, `ic_splash_logo.xml`) | Project's own |
| Icons in UI | Material Icons (Compose) | Apache-2.0 |
| Pose model `feature/assessment/src/main/assets/pose/pose_landmarker_lite.task` (5,777,746 bytes; BlazePose detector + 33-landmark model, float16) | Google MediaPipe, downloaded on 2026-12-22 from https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_lite/float16/latest/pose_landmarker_lite.task (model card: https://ai.google.dev/edge/mediapipe/solutions/vision/pose_landmarker) | Apache-2.0 |
| On-device pose tracking library | `com.google.mediapipe:tasks-vision:0.10.29` (Google Maven) | Apache-2.0 |
| Camera pipeline | AndroidX CameraX 1.4.2 (`camera-camera2`, `camera-lifecycle`, `camera-view`) | Apache-2.0 |
| Challenge demo silhouettes, Touch-to-Score visuals, beeps | Drawn / generated in code (`ChallengePictograms`, `ChallengeGate`, Android `ToneGenerator`) | Project's own |

The original zip stays in the owner's Downloads folder; only the repacked files above ship in the app.
Repacking script: `tools/packglb.py` (drops unused vertex channels, re-encodes textures).
