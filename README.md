# ESF Calisthenics

Android app (Kotlin, Jetpack Compose) that tests an athlete, places them in a category, adapts their training,
rates them with chess-style Elo and takes them step by step to rare calisthenics skills. Everything runs on the
phone: no server and no account.

Progress, next steps and working rules are in [`CLAUDE.md`](CLAUDE.md) (French). Changes per version are in
[`CHANGELOG.md`](CHANGELOG.md). When a document and the code disagree, believe the code.

## Open and run

1. Install **Java 17**. The Java 25 that comes with recent Android Studio versions is too new for Gradle 8.14.3.
2. Open this folder in Android Studio and let Gradle sync. Versions are in `gradle/libs.versions.toml`
   (AGP 8.13, Kotlin 2.3, Compose BOM 2025.10; minSdk 26, targetSdk 36).
3. Run the `app` configuration on a phone or emulator.

```bash
./gradlew :core:domain:jvmTest :core:data:jvmTest :core:designsystem:testDebugUnitTest   # tests
./gradlew :app:assembleDebug -PfreeEdition   # looks like the first public version
./gradlew :app:bundleRelease                 # file for Google Play, see docs/RELEASE.md
```

## Architecture

Dependencies point inwards: `feature → domain → model` and `data → domain`. The domain has no Android code.

| Module | Role |
|---|---|
| `app` | Navigation, dependencies by hand (`AppContainer`), the Hub (`hub/`), purchases and ads (`money/`, off in the free version) |
| `core/model` | Plain `@Serializable` data (Kotlin Multiplatform) |
| `core/domain` | All the rules: tests, Elo, XP, circuits, skills, movements, events, story (Kotlin Multiplatform) |
| `core/data` | JSON files on the phone: `athlete`, `growth`, `rivals`, `session`, `draft` (Kotlin Multiplatform) |
| `core/designsystem` | Theme, shared components, 2D athlete, live tests with sensors |
| `core/avatar3d` | 3D athlete (Filament, SceneView) |
| `feature/*` | Screens: assessment, home, training, ranking, skills, events, records |

## The rules

### 1. Assessment

| Test | Score 25 | Score 50 | Score 75 | Score 100 | Weight |
|---|---|---|---|---|---|
| Max pull-ups | 5 | 12 | 20 | 30 | 1.3 |
| Max dips | 8 | 20 | 35 | 50 | 1.1 |
| Max push-ups | 15 | 35 | 55 | 80 | 1.0 |
| Pistol squats (weaker leg) | 1 | 5 | 12 | 20 | 0.9 |
| L-sit hold (s) | 5 | 15 | 30 | 60 | 1.0 |
| Hollow hold (s) | 20 | 45 | 90 | 150 | 0.7 |
| Burpees in 3 min | 30 | 50 | 70 | 90 | 1.0 |

* Results between two columns are interpolated. The **composite** is the weighted average.
* Beginner < 35 ≤ Intermediate < 60 ≤ Advanced < 85 ≤ **Legend**. Advanced also needs every test ≥ 25, Legend every test ≥ 50.
* The two lowest domains become the athlete's focus.
* **Starting Elo** = 600 + 12 × composite.
* A level is only verified after live tests: camera, motion and proximity sensors, tap counter or timer.

### 2. XP and levels

```
performance  = circuit base XP × completion (capped at 150%)
completion   = +25% of base when the full target is done
streak       = +5% per training day in a row (max +50%)
record       = +50 for beating your best completion on that circuit type
```

Base XP: Beginner 100, Intermediate 150, Advanced 220, Legend 300, Hybrid ×1.2. Completion counts the time of circuits,
EMOM and AMRAP blocks (×0.8 to ×1.2). A session that is too fast to be true gets half the XP and no Elo.
Going from level L to L + 1 costs `100 + 40 × (L − 1)` XP.

### 3. Elo

```
Expected  E  = 1 / (1 + 10^((R_opponent − R) / 400))
New       R' = R + K × (S − E)
K = 40 for the first 30 rated games, then 20, and 10 from 2400
```

* **Workouts** play against the circuit: Beginner 900, Intermediate 1200, Advanced 1500, Legend 1800, +50 for Hybrid,
  −50 without its jumps, −50 with easier moves for missing equipment. `S = clamp(completion − 0.5, 0, 1)`.
  A workout done in full never lowers the rating.
* **Duels** on a test: the higher result wins. The 40 rivals are simulated.
* Quests, gates, skill paths and own circuits give XP but never Elo.
* Titles: Rookie < 1000 ≤ Contender < 1400 ≤ Expert < 1800 ≤ Master < 2200 ≤ Grandmaster.

### 4. Circuits

* **Strength** (sets, long rests), **Endurance** (one big circuit) and **Hybrid** (EMOM, then a 12-minute AMRAP).
* Each slot has one exercise per category. The athlete's place inside the category sets the target.
* Weak domains come first and get more sets. Targets grow by 5% per completed session, up to 30%, and follow how the last one went.
* Age, height and weight (optional), equipment and added weight change exercises, targets and rests (`BodyFit`, `GearFit`).

### 5. Skills and movements

* 289 exercises in the library and 48 skills: Static, Dynamic and Weighted, each with a training path.
* Rarities: Foundation, Iconic, Elite, Rare (Full planche) and Ultra Rare (Maltese, hidden until Legend).

## Limits without a server

Rivals are simulated, clubs and friends travel in messages, events travel in messages, and nobody reviews video proofs.
What comes next is in [`docs/ROADMAP.md`](docs/ROADMAP.md).
