# iOS plan

## Done in v8 (shared code)
`core:model`, `core:domain` and `core:data` are now **Kotlin Multiplatform** modules:
- Targets: `jvm` (consumed by the Android app), `iosArm64` (iPhones and iPads) and `iosSimulatorArm64` (the simulator on Apple-silicon Macs).
- The code is pure Kotlin. Swaps made for this:
  - `kotlin.uuid.Uuid` instead of `java.util.UUID`;
  - `kotlin.time.Clock` instead of `System.currentTimeMillis`;
  - an ISO-week calculation instead of `java.time`;
  - `kotlin.math` instead of `java.lang.Math`.
- Files go through **okio** (`FileSystem` + `Path`), so the same JSON stores work on iOS. The JVM helpers in `core/data/src/jvmMain` keep the Android `File` constructors.
- Everything about assessment, Elo, circuits, skills, records, the anime look, growth, entitlements and challenge links is shared.

On Windows the iOS targets are skipped (`kotlin.native.ignoreDisabledTargets=true`); they compile on a Mac.

## Phase 2: iOS app (needs a Mac)
| Need | Notes |
|---|---|
| Mac with Xcode 16+ | Apple silicon recommended |
| Apple Developer Program | $99 / year, for TestFlight and the App Store |
| UI | Compose Multiplatform (iOS stable since 1.8) for most screens, so the Android Compose code moves to `commonMain` |
| 3D athlete | `expect/actual`: Filament also runs on iOS (Metal), and SceneView's model loading is replaced by gltfio directly, or SceneKit/RealityKit with the same GLB. The anime `.mat` materials recompile with `matc -a metal`. |
| Pose tracking | MediaPipe Tasks for iOS (`MediaPipeTasksVision` pod), same `pose_landmarker_lite.task` model |
| Sensors | CoreMotion (accelerometer, gyroscope) behind the same rep-detector interfaces |
| Camera / video | AVFoundation (capture), and AVAssetWriter for the 9:16 clip |
| Purchases | StoreKit 2. Same product ids; `Store` interface becomes `expect/actual` |
| Ads | Google Mobile Ads iOS SDK + UMP, plus the ATT prompt (App Tracking Transparency) |
| Share / deep links | `UIActivityViewController`; custom URL scheme `esf://` plus Universal Links once there's a domain |

## Steps
1. Add a `shared` UI module (Compose Multiplatform) and an `iosApp` Xcode project (KMP wizard template).
2. Move the screens from `feature/*` to `commonMain`. Android-only parts (CameraX, SceneView, Billing, AdMob, Media3) go behind interfaces with `androidMain` / `iosMain` actuals.
3. Run `./gradlew :core:domain:iosSimulatorArm64Test` on the Mac to run the shared tests on iOS.
4. Ship to TestFlight, then the App Store review.
