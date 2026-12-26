# Counting with the phone in the pocket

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
| Push-ups, 84 sets | 0 sets counted | not offered any more: the hips turn by 10 to 20° only |
| Walking and resting, 1,441 tries of up to 30 s | | false reps in 34 (dips), 53 (burpees), 86 (squats) and 187 (pull-ups) of them |

Five recordings of 10 squats played through the real page (`LiveChallengePanel`, drawn without a phone) gave 10, 10, 10, 10 and 11.

**Not proven yet:** pull-ups, dips and burpees with a real person (the dataset has none in this form), any set on the Redmi, how loud the beeps are in a pocket.

## Changing a threshold
Check it on recordings of real people, not only on made-up signals: the old detector passed all of its made-up tests. The level
test can record the sensors of a set (`SensorLogger`, a switch on its page).
