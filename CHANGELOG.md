# Changelog

## v7 — 2026-12-22 · Trustworthy assessment
### Added
- Rules table (`ChallengeRules`) for 4 challenge types (dynamic, strict pull/dip, isometric, single-side) plus conditioning: start position, what counts, no-rep, warm-up, cap, tempo, rest, checklist, allowed sensor modes.
- Progression tree (`ProgressionTree`): 6 patterns × 5–7 levels mapped onto the existing test anchors. Hitting the cap with clean reps steps up to the harder variation straight away; 0 clean reps steps down.
- Pre-test screen: looping demo, the 3 rules, mode picker, warm-up tick before "I'm ready", burn-vs-joint-pain message, Pain / stop always on screen, auto-end after 2 form breaks in a row.
- Form checklist after each set; any "No" logs the set at the easier progression.
- Rest 2–3 min between tests; skipping it flags the next test (not counted for verification).
- Tempo metronome (2-1-1, 3-1-1, 2-1-2) with beeps and vibration.
- Touch-to-Score (proximity, on the beat): Perfect / Good / Miss, combo, score, boss bar.
- Pocket mode (accelerometer): gravity filter, lobe rep detection, kip / swing / short-range (half rep) rejection, smoothness score.
- Hold sensor (tilt) for L-sit and hollow holds.
- Camera mode: MediaPipe Pose Landmarker (on-device) + CameraX, framing check, One-Euro smoothing, rep state machines and hold windows; "✓ Verified (camera)" badge.
- Anti-cheat: >150 % of recent best (tap mode) or >1 tier up within a day → flagged, hidden from leaderboard and events until redone with a sensor or camera.
- Conservative start: unverified athletes train at 65 % of the self-report, ramped by an RPE 1–10 prompt after each workout.
- 15 s proof clip (recorded with the phone camera, kept on the phone) replaces the video link for Iconic, Rare and Ultra Rare skills; rules shown on skill claims and mastery attempts.
- Opt-in sensor logging for a future rep AI (`docs/AI_PLAN.md`).
- Debug simulator (debug builds only): scripted sensor traces and pose replays through the real detectors; simulated circuits are labelled and never saved.
- Docs: `docs/TESTING_ON_PHONE.md`, `docs/AI_PLAN.md`; ROADMAP notes what needs a backend.
### Changed
- Debug APK carries native code for arm64, armv7 and x86_64 only (x86 dropped, −22 MB).
- 27 new unit tests (90 total).

## v6 — 2026-12-22
### Changed
- Skills page: every skill now shows a black silhouette of the movement itself (with its bar, pole, wall or floor) instead of a star. Locked skills are greyed with a lock badge, unlocked ones get a check badge, the hidden Legend skill stays "?". The detail sheet shows the silhouette large. Drawn as vectors (`SkillPictograms` + `SkillSilhouette`), with TalkBack labels. 3 new tests (63 total).

## v5 — 2026-12-22
### Added
- Lifelike 3D athlete: Quaternius "Universal Base Characters" (CC0) male and female bodies with a full humanoid skeleton.
- `HumanPoser`: poses the skeleton into the best skill (standing, muscle-up, front lever, human flag, planche, handstand) by aiming each bone at the rig, and reshapes it from scores (collarbones and chest from push, back taper from pull, limb thickness from arms/legs, leaner with endurance, small seeded variation in height and width). 4 new unit tests (60 total).
- Skin tone and outfit colour applied to the body texture; hair styles and hair colour from the look; beard on some male athletes (seeded); body chosen from presentation.
### Kept
- Lighting (IBL, warm key with soft shadows, tier rim light, Legend rainbow), floor and crowns; the shape-built figure is the fallback if the model fails to load.

## v4 — 2026-12-22
### Added
- Android 12 SplashScreen with an animated logo (ring draws, mark fades in) and a zoom-out exit; adaptive launcher icon.
- Onboarding: hero with parallax glow orbs and an athlete cycling through skills; "builds itself as you choose" page; "Honest by design" page; haptics on page and choice changes.
- `:core:avatar3d`: Filament/SceneView athlete with PBR skin/cloth/metal, IBL, sun key light with soft PCF shadows and contact shadows, tier-coloured rim light (rainbow for Legends), SSAO, bloom, breathing chest and floating crowns.
- My Athlete screen: drag to orbit, pinch to zoom, compare side by side with the #1 rival, 2D toggle, "built from your training" breakdown.
- Home hero shows the 3D athlete; returning-athlete greeting with today's session.
- `AvatarRig`: one skeleton for all 6 poses used by both renderers; 5 new unit tests (56 total).
### Changed
- 2D avatar re-shaded (gradients, rim light, AO outline, floor shadow) as the fallback.
- Look chosen in onboarding is saved right after the self-report test.

## v3 — 2026-12-16
- World records, mastery grades, avatar, Compete tab (Ranking | Events | World).
### Fixed
- Bottom navigation `popUpTo(home)`; avatar animation throttled to ~12 fps for slow devices.
