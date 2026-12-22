# Design research — v4 (2026-12-22)

Sources: the most-starred repositories on GitHub topics `frontend`, `css`, `javascript`, `project-management`,
plus the SceneView / Google Filament sources. The web ideas are translated to native Jetpack Compose (no WebView).

| Seen on GitHub | What it teaches | How ESF applies it (Compose) |
|---|---|---|
| react, vue, vite | Small, declarative, state-driven components | Stateless composables (`AvatarEditor`, `AthleteStage`) + ViewModels with StateFlow |
| tailwindcss, bootstrap, daisyui | Design tokens and a constrained scale | `EsfColors`, `Motion` tokens (SHORT/MEDIUM/LONG/STAGGER, bouncy/gentle springs) |
| animate.css, anime.js | Purposeful, short, staggered motion; easing presets | Staggered step cards, spring page dots, logo ring sweep, splash exit zoom |
| css-protips, normalize, Front-End-Checklist | Respect `prefers-reduced-motion`, a11y labels, sane defaults | `LocalReducedMotion` (system animator scale = 0 turns off loops, splash exit, 3D breathing); TalkBack descriptions of the avatar (`AvatarEngine.describe`), headings |
| three.js | Real-time PBR: IBL, key + rim light, shadow maps, tone mapping | Filament via SceneView 2.3.0: neutral IBL, sun key light with PCF soft shadows and contact shadows, tier-coloured rim light, SSAO, bloom, MSAA |
| expo, ionic | Native entry: splash → onboarding → first value fast | Android 12 SplashScreen API (animated vector), 3-page onboarding, the look picked there is saved right after the test |
| airbnb style guide, prettier, TypeScript | Consistency and types | Kotlin data classes, one shared `AvatarRig` skeleton for 2D and 3D, unit tests |
| playwright | Test the real UI | adb-driven emulator run from cleared data, screenshots in `screenshots/v4` |
| architecture-decision-record, Plane, OpenProject, AppFlowy, focalboard | Written decisions, roadmap, changelog | `docs/ROADMAP.md`, `CHANGELOG.md`, `docs/ASSETS.md`, ADRs below |

## Decisions (ADR style)
1. **3D engine: SceneView 2.3.0 (Filament 1.56).** Native, Apache-2.0, PBR + shadows + IBL out of the box, Compose API.
   Newer 4.x needs newer AGP/Kotlin than this project. Fallback: the shaded 2D Canvas avatar when GLES < 3.0 or the user picks 2D.
2. **Body: procedural primitives, not a downloaded model.** A licence-clean rigged glTF (e.g. CC0 Quaternius) would look
   more human but is a third-party download, which I did not do without asking. Capsules and ellipsoids follow a
   shared skeleton, so proportions come from real scores and all 6 poses work without animation clips.
3. **One skeleton for 2D and 3D** (`core/domain/avatar/AvatarRig.kt`), so both renderers agree and it is unit-tested.
4. **Onboarding before the test**, look saved after the athlete exists (`AppContainer.pendingPrefs`).
