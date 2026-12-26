# Roadmap

The order of the next steps, and who does them, is in [`CLAUDE.md`](../CLAUDE.md), part 2. This page is the longer view. Details per version: [`CHANGELOG.md`](../CHANGELOG.md).

## Done
- **v1 to v4:** level test, live verification, Elo, duels, events, circuits, skills, XP and streaks; world-record ladder, mastery grades; real-time 3D athlete, onboarding, reduced motion and TalkBack labels.
- **v5 to v7:** human bodies posed into skills, black skill silhouettes; trustworthy assessment with rules, sensors, camera mode, flags and proof clips.
- **v8:** anime style, Hub, share cards and clips, challenge links, weekly challenge, season, crews; ESF Pro, cosmetics and optional videos (off in the free version); record attempts; Day and Night; tablet rail; Kotlin Multiplatform core; API 36.
- **v10:** daily quest, comeback quest, status window, case of the week, gates, shadow squad, your own case (see `STORY_IDEAS.md`).
- **0.9.0:** free first version for Google Play, camera fixed in the release build, a workout done in full never lowers Elo.
- **Since 0.9.0:**
  - realistic and varied athletes, 20 garments, body shaped by age, height and weight;
  - the 3D athlete performs 279 moves with closed hands, balanced weight and equipment that moves along;
  - 289 moves, 48 skills, choice of equipment and added weight;
  - every exercise of a workout can be counted by the phone, one method for the whole workout;
  - workouts, sign-up and live tests survive the app being closed;
  - Your events with friends, Near you, colours by the hour;
  - every exercise shown before choosing it, athlete passport with your own photo, music and voices for each level;
  - pause for an injury or illness, camera privacy in plain sight;
  - skill paths and special training that follow the chosen equipment;
  - animated tabs and pages, a fit for every phone size, workout pill, lock screen and widget, with the same five tabs;
  - world map with workout parks and the approximate location;
  - training days with a one-tap move, and a 2-minute first workout before the level test;
  - workouts that go easy on a sore wrist, elbow or shoulder;
  - the 3D athlete appears sooner after opening the app, and GitHub draws it at every change.

## In progress
- A film and new pictures for Google Play.

## Next
- **Launch:** real phone checks, closed test (12 testers, 14 days), then production (`PLAY_LAUNCH_CHECKLIST.md`, `RELEASE.md`).
- Camera counting tuned with real people: light, distance and angle for each exercise.
- 3D for the last 6 drawn moves: releases of the bar, `swing_90`, `swing_270` and the shoulder flag.
- Smoother changes between poses.
- App Links on a web domain, so that challenge and event links open from any messenger, with a QR code on the card.
- Location button when the app targets Android 17 (API 37), a Google Play rule for one-time location.
- Event Organizer Pass, sold outside the app: the phone as judge of an event is built and free for now (`JudgeScreen`); the unlock code is missing.
- iOS app (`IOS_PLAN.md`); needs a Mac.
- Rep-recognition model (`AI_PLAN.md`) once enough athletes share their sensor logs.
- Material 3 Expressive theme once AGP 9.1 and compileSdk 37 are adopted.

## Needs a server
Everything stays on the phone today. A server would need user accounts, a new privacy policy and data safety form, and a web page to delete an account. It would bring:
- real leaderboards and weekly rankings between people, online crews;
- event chat with reporting, blocking and removal, and a public event map;
- profiles and results on several phones;
- reviewed proof clips, anti-cheat across accounts, purchase checks.
