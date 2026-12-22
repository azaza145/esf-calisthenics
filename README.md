# ESF Calisthenics

Android app (Kotlin + Jetpack Compose) that tests an athlete, places them in a category, adapts training
circuits to them, gives XP for every workout, ranks everyone with chess-style Elo, and tracks a tree of
iconic skills including one **Rare** and one **Ultra Rare**.

## Open and run

1. Open this folder in Android Studio (Ladybug or newer).
2. Let Gradle sync (AGP 8.7.3, Kotlin 2.1.0, Compose BOM 2024.12.01, minSdk 26, targetSdk 35).
3. Run the `app` configuration on a device or emulator.

Pure-Kotlin logic tests run without a device: `./gradlew :core:domain:test :core:data:test`.

## Architecture

Inspired by the three references: Clean Architecture layering (android10/Android-CleanArchitecture),
a modular Compose app with a `core:model` / `core:data` / `core:designsystem` / `feature:*` split
(android/nowinandroid), and a dark, gradient-heavy polished UI (SimpMusic).

```
app                     MainActivity, navigation, manual DI (AppContainer)
feature/assessment      7-test onboarding + result reveal
feature/home            profile, level/XP, Elo, streak, recent sessions
feature/training        adaptive circuits (Strength / Endurance / Hybrid), session logging
feature/ranking         Elo leaderboard + head-to-head duels
feature/skills          skill tree with rarities, claim flow, video proof for Ultra Rare
core/designsystem       theme, tier/rarity colours, shared components
core/domain   (JVM)     engines + use cases + repository interfaces  ← all the maths lives here
core/data     (JVM)     JSON-file repositories (offline first), rival seeding
core/model    (JVM)     plain @Serializable data classes
```

Dependencies point inwards: `feature → domain → model`, `data → domain`. Domain has no Android code.

## 1. Assessment → category

| Test | Score 25 | Score 50 | Score 75 | Score 100 | Weight |
|---|---|---|---|---|---|
| Max pull-ups | 5 | 12 | 20 | 30 | 1.3 |
| Max dips | 8 | 20 | 35 | 50 | 1.1 |
| Max push-ups | 15 | 35 | 55 | 80 | 1.0 |
| Pistol squats (weaker leg) | 1 | 5 | 12 | 20 | 0.9 |
| L-sit hold (s) | 5 | 15 | 30 | 60 | 1.0 |
| Hollow hold (s) | 20 | 45 | 90 | 150 | 0.7 |
| Burpees in 3 min | 30 | 50 | 70 | 90 | 1.0 |

* Each result is interpolated linearly between those anchors to 0–100.
* **Composite** = weighted average. Beginner < 35 ≤ Intermediate < 60 ≤ Advanced < 85 ≤ **Legend**.
* **Balance floor**: Advanced needs every test ≥ 25, Legend every test ≥ 50, otherwise the athlete drops a tier
  (a huge upper body with no legs is not a Legend).
* The two lowest domains become **focus areas**; a strength/endurance gap ≥ 15 recommends Hybrid.
* **Starting Elo** = 600 + 12 × composite (0 → 600, 50 → 1200, 85 → 1620, 100 → 1800).
* A re-test changes the tier only; rating must be earned.

## 2. XP and levels

```
performance  = circuit base XP × completion (capped 150%)
completion   = +25% of base when 100% of the targets are done
streak       = +5% per consecutive training day (max +50%)
record       = +50 when you beat your best completion on that circuit type
skill unlock = Foundation 200 · Iconic 600 · Rare 2,000 · Ultra Rare 10,000
```

Base XP per circuit: Beginner 100, Intermediate 150, Advanced 220, Legend 300, Hybrid ×1.2.
Level L → L+1 costs `100 + 40 × (L − 1)` XP (level 10 at 2,340 XP, level 50 at ~52k).

## 3. Elo ranking (same maths as chess)

```
Expected  E  = 1 / (1 + 10^((R_opponent − R) / 400))
New       R' = R + K × (S − E)
K = 40 for the first 30 rated games, 20 after, 10 at 2400+
```

Two kinds of rated "games":

* **Workouts vs the circuit.** Every circuit has a rating: Beginner 900, Intermediate 1200, Advanced 1500,
  Legend 1800 (+50 for Hybrid). Score `S = clamp(completion − 0.5, 0, 1)`: 50% done is a loss, exactly 100%
  is a draw, 150% is a win. So a 1100 athlete who just finishes a Beginner circuit *loses* a few points, and
  the only way up is beating harder circuits or out-performing the targets. Ratings converge on true level.
* **Duels vs another athlete** on any assessment test: higher result wins (1), equal draws (0.5). Both move.

Titles: Rookie < 1000 ≤ Contender < 1400 ≤ Expert < 1800 ≤ Master < 2200 ≤ Grandmaster.
When your rating gets within 100 of the next tier's circuit rating the app tells you to re-test.

Rivals are simulated offline (40 seeded athletes; their duel result comes from their rating with ±15% noise).
Replace `RivalRepository` with a backend to get real people.

## 4. Adaptive circuits

* Each movement slot has a 4-step progression, one per tier (e.g. pull: Australian row → pull-up →
  chest-to-bar → archer pull-up).
* Target reps come from a per-tier, per-mode range; where the athlete sits inside their tier for that domain
  picks the point in the range.
* Focus (weak) domains go first, are flagged, and get an extra set/round.
* +5% targets per session where 100% was hit, up to +30% (progressive overload).
* You can pick your tier, one below (deload) or one above (play up: harder exercises, higher-rated circuit).
* **Strength**: straight sets, long rest. **Endurance**: one big circuit, short rest.
  **Hybrid**: strength EMOM, then a 12-minute conditioning AMRAP (×1.2 XP, +50 circuit rating).

## 5. Skills

Foundation: crow, wall handstand, L-sit, pistol squat.
Iconic: muscle-up, freestanding handstand, human flag, back lever, front lever, straddle planche, one-arm pull-up.
**Rare — Full planche**: needs straddle planche + freestanding handstand, Advanced tier, 1700 Elo.
**Ultra Rare — Maltese**: hidden ("???") until Legend; needs full planche + front lever, 2000 Elo and a video proof link.

## Not done yet

* No backend: leaderboard rivals are simulated, video proof is a link that is not reviewed.
* Manual DI instead of Hilt, JSON files instead of Room: both are easy swaps behind the repository interfaces.
