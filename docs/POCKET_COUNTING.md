# Counting with the phone in the pocket, and by rhythm

Code: `PocketCounter` (rules, no Android), `PocketPanel` (page, sounds, screen). Tests: `V31PocketCounterTest`, `V7SimulatorTest`, and
"Counting with the phone in the pocket" in `.github/scripts/walk.py`.

## The set, step by step
1. **Start**, then 5 seconds to put the phone away. Dark for 0.7 s on the proximity sensor ends the wait early.
2. **Hold still** for 0.7 s: this is the start position. The phone buzzes twice. Someone who starts without holding still is counted too, from the second rep on, and the first one is then added.
3. **Reps.** A beep and a short buzz for each one, a double buzz for one that doesn't count.
4. **End:** the target, 10 s without a rep, two faults in a row after a good rep, or Stop. Before the first good rep, nothing ends the set by itself.
5. Nothing felt: "Nothing measured", with Try again, Count by taps, or 0. Never a measured 0.

## How a rep is felt
| Movement | What is followed | One rep |
|---|---|---|
| Squats, split squats, step-ups, pistols | Angle of the thigh from the start position, from the direction of gravity | Out by 50° or more and back. 30 to 50° is a half rep. |
| Pull-ups, dips | Height, from the size of the acceleration, forgotten over 1.3 s | 12 cm or more in that measure, and at least half the usual travel. A jerk over 7 m/s² is a kip, a thigh that turns over 35° a kick. |
| Burpees | Lying, then upright | 0.3 s lying, then 0.25 s upright |

No fixed threshold is compared with a fixed zero: a pocket lets the phone slip, so each rep is measured from its own turning points.

## How it was checked (26 December 2026)
Public dataset MM-Fit (Strömbäck and others, 2020): people training with a phone in the trouser pocket. The licence of the recordings is not
clear, so they were only used to check on a work machine and are **not** in this repository.

| | Old detector | New counter |
|---|---|---|
| Squats, 83 sets | 0 sets counted | 82 right within one rep, 75 exact, none at 0 |
| Push-ups, 84 sets | 0 sets counted | not by rules: the hips turn by 10 to 20° only. See "By rhythm" |
| Walking and resting, 1,441 tries of up to 30 s | | false reps in 34 (dips), 53 (burpees), 86 (squats) and 187 (pull-ups) of them |

Five recordings of 10 squats played through the real page (`LiveChallengePanel`, drawn without a phone) gave 10, 10, 10, 10 and 11.

**Not proven yet:** pull-ups, dips and burpees with a real person (the dataset has none in this form), any set on the Redmi, how loud the beeps are in a pocket.

## By rhythm: everything that has no rule of its own (28 December 2026)
Code: `RhythmCounter` (pocket and camera), `PoseRhythmCounter` (camera), `CountTrust` (how sure). Tests: `V37RhythmTest`.

A push-up turns the hips by 10 to 20° only, so no rule finds the single rep: the best try at one got 23 of 84 real sets right within one.
But the movement comes back. So the whole recording is looked at again every second or two:
1. Gravity and slow drifts go, and a knock counts for no more than twice the usual movement.
2. Which time between two reps makes the recording most like itself, one rep later? The shortest of the good answers.
3. In the direction the phone (or the body) moves in most, how many tops follow each other without a hole of 1.9 reps?
4. The first and the last ones only count if they look like the ones between them. That takes off getting into place and getting up.

The same numbers for the pocket and the camera, for every exercise. **It counts and does not judge:** half reps count, and the number can be one off.
So it says "give or take 1", or "not sure, please check the number" when the reps were too unlike each other. Such a set isn't marked as measured.

Checked on MM-Fit (as above, not in this repository). Half of the sets of each kind were set aside while the method was chosen, and did about as well.

| Sets of real people | Pocket: right within one | Camera: right within one |
|---|---|---|
| Squats | 83 of 83 | 62 of 62 |
| Push-ups | 77 of 84 | 62 of 65 |
| Jumping jacks | 67 of 77 | 56 of 57 |
| Sit-ups | 51 of 65 | 60 of 65 |
| Lunges, legs taking turns (within one pair) | 79 of 80 | 60 of 62 |
| Rows, shoulder presses, lateral raises, triceps extensions | not tried | 238 of 244 |
| Curls with one arm after the other | not tried | the pairs, not the arms: 59 sets |
| Resting and walking, 451 stretches of 20 s | | 2 would have shown a count that calls itself sure |

A person who walks about with a set running in the pocket does get reps: walking comes back too. The set ends 10 s after the last rep.

**The library.** Nobody was recorded doing most of its exercises. `V37RhythmTest` lets the body of the app do each one with a phone on its thigh, at any
angle, at 4 paces, tiring, and again as a drawing in front of the camera. An exercise is offered in the pocket only when at least 15 of 16 tries are right
within one and the phone feels about as much as in a push-up; the lists are `POCKET_RHYTHM` and `UNSEEN` in `WorkoutCounting`. This finds what can't work. It
doesn't prove that the rest works on people. Exercises that turn upside down or let go of the bar are left out of the pocket: the phone would fly out.

**Not proven yet:** any of it on a phone, in the app, with a real person.

## What it learns from the athlete
`CountBook` lays every count next to the number the athlete saved. From three right sets of an exercise it knows the usual time of a rep. A count at less than 0.6 or more than 1.7 times that is doubted: the usual mistakes of a rhythm are half and double. The same correction three times in a row is remembered too. It only warns; it never changes a number. These two limits are a choice, not yet tried on people. The numbers of this page are shown in the app (`CountProof`): change them together.

## Changing a threshold
Check it on recordings of real people, not only on made-up signals: the old detector passed all of its made-up tests. The level
test can record the sensors of a set (`SensorLogger`, a switch on its page).
