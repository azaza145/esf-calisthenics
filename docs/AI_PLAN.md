# Rep-recognition AI: plan (not trained yet)

Today every mode counts reps with hand-written, unit-tested rules (`core/domain/challenge/RepDetectors.kt`,
`PoseRules.kt`). This plan is for a learned model that would later sit next to the rules, not replace them.

## Goal
From 2–4 s of phone motion data (accelerometer + gyroscope, 50 Hz), say per window:
exercise (pull-up, dip, push-up, squat, burpee, hold, rest) and rep quality (clean, half rep, kip, swing).
Runs fully on the phone, under 1 MB, under 5 ms per window.

## Model
- Input: windows of 128 samples × 6 channels (acc xyz, gyro xyz), gravity removed, per-channel z-score.
- 1D CNN front end: 3 × [Conv1D(k=5) → BatchNorm → ReLU], 32 → 64 → 64 filters, max-pool ×2.
- GRU (64 units) over the CNN features for timing (rep rhythm, pauses at the bottom).
- Two heads: exercise (softmax) and quality (softmax). Rep counting stays with the peak/lobe logic,
  the model labels each rep it finds.
- Export: TensorFlow Lite, int8 post-training quantisation; run with the LiteRT interpreter already
  pulled in by MediaPipe (no new runtime).

## Data
| Dataset | What it gives | Use |
|---|---|---|
| MM-Fit (Strömbäck et al., 2020) | Phone + watch + earbud IMU with video, 10 exercises incl. push-ups, squats, dips, with rep labels | Main pre-training set for exercise + rep boundaries |
| PAMAP2 (Reiss & Stricker, 2012) | 9 subjects, 3 IMUs, 18 daily/sport activities | "Not exercising" / rest class, robustness |
| WISDM (Weiss, 2019) | 51 subjects, phone + watch accelerometer/gyro, 18 activities | Phone-in-pocket placement, more people |
| ESF opt-in logs (this app) | Real sets with the app's own labels (clean / kip / swing / half_rep) | Fine-tuning on calisthenics specifics (pull-ups, kipping) |

Check each dataset's licence before training; keep only what allows it.

## App logs (already built, off by default)
Verification intro → "Help train the rep AI". Each set is saved on the phone only, in
`Android/data/com.esf.calisthenics/files/sensor_logs/<time>_<TEST>_<MODE>.json`:

```json
{"schema":1,"test":"PULL_UPS","mode":"POCKET",
 "columns":["sensor","t_ms","x","y","z"],
 "samples":[["accel",0,0.0123,9.8061,0.2210], ...],
 "reps":[{"t":2140,"label":"clean","grade":"GOOD"},{"t":4410,"label":"kip","grade":"MISS"}]}
```
No name, no account id, no video. Sets produced by the debug simulator are never logged.
Nothing is uploaded; exporting the folder is a manual step until there is a backend.

## Training steps (later)
1. Pre-train on MM-Fit + WISDM windows (exercise head), PAMAP2 for the rest class.
2. Fine-tune both heads on ESF logs; hold out whole people, not windows, for testing.
3. Targets before shipping: exercise accuracy ≥ 95 %, quality macro-F1 ≥ 0.85, rep-count error ≤ 1 per set
   on held-out people; never worse than the current rules on the unit-test traces.
4. Ship behind a flag; when the model and the rules disagree, the set is marked for review, not rejected.
