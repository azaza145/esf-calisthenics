# Roadmap

## Done
- v1–v2: self-report test, live verification, Elo ranking, duels, events, circuits, skills, XP and streaks.
- v3: world-record ladder (24 records, official + community), skill mastery grades, unique avatar from scores and preferences, Compete tab.
- v4: animated splash and launcher icon; 3-page onboarding with live avatar builder; real-time 3D athlete (PBR, soft shadows, rim light, AO); My Athlete orbit view with rival comparison; reduced-motion and TalkBack support.

- v5: lifelike human bodies (Quaternius CC0) posed into skills and shaped by scores.
- v6: black skill silhouettes instead of stars.
- v7: trustworthy assessment: rules table per challenge type, progression tree with step-up/step-down, pre-test screen, form checklist, tempo metronome, Touch-to-Score, pocket and hold sensors, MediaPipe camera mode, anti-cheat flags, conservative start + RPE, proof clips, debug simulator.

- v8: anime cel-shaded athlete + 5 archetypes, anime portrait and share cards, 9:16 clips, challenge links, weekly challenge, season pass, crews, streak freeze; ESF Pro (Play Billing), cosmetics, optional rewarded video with consent; Official Record Attempt evidence pack; Night/Day themes; tablet rail; Kotlin Multiplatform core (iOS-ready); API 36.

- v10: daily quest, comeback quest, status window, case of the week, gates, shadow squad and your own case (see STORY_IDEAS.md).

## In progress
- Clothing variety per style (tops, ninja suit) on the human body.

## Next
- **Launch:** closed test (12 testers × 14 days), then production on Google Play (see PLAY_LAUNCH_CHECKLIST.md and RELEASE.md).
- App Links on a web domain so challenge links open from any messenger, with a QR code on the card.
- Material 3 Expressive theme once AGP 9.1 / compileSdk 37 are adopted.
- iOS app (Compose Multiplatform UI, see IOS_PLAN.md); needs a Mac.
- Online weekly leaderboard, online crews, brand-sponsored challenges, server-side purchase verification.
- Train the rep-recognition model described in `docs/AI_PLAN.md` once enough opt-in sensor logs exist.
- Camera mode tuning on real phones (lighting, distance, angle per exercise); pull-up and squat replays.
- **Needs a backend (not offline):** cloud sync of profiles and results across phones; real leaderboards between people; coach / community review of flagged results and proof clips; upload of proof clips; server-side anti-cheat across accounts. Today everything stays on the phone.
- Finger grip poses on the bar; animated transitions between poses (Quaternius Universal Animation Library, CC0, would need approval).
- 2D snapshots of the 3D model for leaderboard rows.
- Live grade-up celebration that animates the pose change in 3D.
- Baseline profiles to cut first-frame time of the 3D view.
