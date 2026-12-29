# Free Flow: the camera names the movement

ANWAR asked for it on 26 December 2026: a free training mode where the camera detects the movement by itself and counts it, and the athlete only taps Next. The name was left to Claude.

Code: `FreeFlow.kt` (recognition), `FlowWorkout.kt` (saving), `FlowPanel.kt` (pages), `FreeFlowScreen.kt` (route `hub_flow`, opened from Train), `FlowReplay.kt` (debug replay). Tests: `V32FreeFlowTest`.

## How a movement is recognised
There is no trained model for this, only rules on the 33 body points that MediaPipe already gives. A rule looks at **what stays in place and what moves**:

| What stays | What moves | Name |
|---|---|---|
| Hands, below the shoulders | Shoulders down and up, body level | Push-ups |
| | the same, hips high, shoulders low | Pike push-ups |
| | the same, upside down | Handstand push-ups |
| | the same, body upright, feet along with it | Dips |
| | the same, body upright, feet on the floor | Bench dips |
| Hands, above the shoulders | Shoulders up to the hands | Pull-ups |
| | the same, past the hands | Muscle-ups |
| | the same, feet on the floor | Body rows |
| | Knees or feet up, shoulders still | Hanging knee or leg raises |
| Feet | Hips down and up | Squats; one free leg straight in front: pistol squats; knees at different heights, or a step: lunges |
| Feet and hips, lying | Shoulders up | Sit-ups, crunches |
| Feet and shoulders, lying | Hips up | Glute bridges |
| Nothing | Hands over the head while the feet go apart | Jumping jacks |
| | From standing to the hands and back | Burpees |
| Everything, for 3 s | | Plank, handstand, planche, elbow lever, dead hang, front lever, L-sit |

- Lengths are measured in **body lengths** (shoulder, hip, knee, ankle), so the distance of the phone doesn't matter.
- One rep alone proves nothing (sitting down looks like a squat): a set starts with the second rep and then has both. Pull-ups, muscle-ups and handstand push-ups start with the first.
- Another movement twice in a row, or a pause of more than 9 s, starts a new set. So does Next.
- Without feet, knees, hips or shoulders in the picture nothing is counted: that is the athlete at the phone.
- It can't tell chin-ups from pull-ups, or a front lever from a back lever. The page at the end lets the athlete correct every name and number.

## What was checked
- **Real people:** the 2D body points of the public MM-Fit recordings (three-quarter view). 311 sets of five movements: 305 with the right name, 294 counted within one rep. In 605 minutes of rest and walking between the sets: 2 wrong sets (3 more were jumping jacks of 10 that nobody had labelled). Dumbbell curls, rows, presses and raises: nothing counted; 1 of 64 sets of triceps extensions read as a hang. The rules were tuned on these same recordings, so expect less from new people. The recordings' licence is unclear: never put them in Git.
- **Drawn figures only:** everything on a bar, on parallel bars, upside down, and all holds. The app's own drawings of the exercises play the athlete, with some shaking added.
- **Never checked:** a real person in front of the phone's camera, two people in the picture, a phone lower or higher than the hips, darkness.

## What is saved
Every set goes to `draft.json` as it is counted and can be taken up again for 6 hours. A saved training is a workout of the athlete's own: XP by the time it took, streak, history of each exercise, never Elo.

## Form
`FlowForm` reads what the counter measured of each counted rep: how long it took and how far the body went, in body lengths, and for push-ups how far the hips are from the line between shoulders and feet.

| It says | When |
|---|---|
| The last reps were shorter | last third 15% shorter than the first third, from 6 reps |
| Rep n was shorter | under 75% of the middle rep, from 4 reps |
| Half reps not counted | the movement was right, the range too small |
| Hips hung down, or too high | more than a tenth of the body length off the line |
| You slowed down: a hard set | last third 30% slower than the first third, without the first rep, from 7 reps |

On the recordings of real people (304 sets of 6 reps or more): middle-half spread of the depth inside a set 2 to 4% for squats, 6 to 11% for push-ups, 7 to 13% for lunges; hips in push-ups between -2% and +8% in nine sets out of ten. The limits stand outside of that. Nobody judged the form of those people, so it is not known how often a warning is right. Never tried with a phone's camera.

## Joints, left and right (`JointRead`)
What one camera can honestly say, and nothing more.

| It says | When |
|---|---|
| Knee, elbow or hip: from about 170° to about 80° | seen from the side (shoulders under 9% of the body wide, about 20° off at most); pull-ups: from the front. Rounded to 10° |
| Nothing, and where to put the phone | any other view, or the joint was hidden |
| One shoulder went further | from the front, squats, pull-ups and dips: more than 4% of the body, the same side in 80% of at least 6 reps |
| One leg less deep | lunges and pistol squats, from the side: 15° or more between the legs, 3 reps each at least |
| More reps on one leg | lunges and pistol squats: a difference of 4 or more. One leg a set is a choice and says nothing |
| Arms stayed bent | push-ups, dips, pull-ups: under 135° at the straightest |

**How far off.** Next to laboratory cameras, single cameras are 15 to 30° off: lunges with OpenPose, knee 16 to 29° and hip 15 to 25° RMSE ([Sensors 2025, 25, 799](https://www.mdpi.com/1424-8220/25/3/799)); MediaPipe 2D in simple movements of one person, knee 32 to 37° and hip 15 to 35° of bias, elbow 2 to 4° ([Frontiers 2025](https://www.frontiersin.org/journals/sports-and-active-living/articles/10.3389/fspor.2025.1712332/full)). BlazePose with squats works best from the side ([arXiv 2608.24384](https://arxiv.org/pdf/2608.24384)). So the page says "about" and how far off it can be, and only a large fault is called one. The usual limit of 10 to 15% between two sides is not well supported either ([review](https://irep.ntu.ac.uk/id/eprint/44007)): our limits come from the noise of the camera, not from health.

**On the recordings of real people** (304 sets): in a slanted view the left and the right knee of the same squat differ by up to 80°, which is why no angle is given there. From the side, the reps of one set stay within 2 to 5° of each other. Shoulders of the 27 squat sets seen from the front: 95% within 2%. No squat set got a warning about its shoulders, 3 of 60 lunge sets got one about the number of reps on each leg. Nobody had judged the form of these people. Never tried with a phone's camera.

Two trainings are never compared by depth, because the phone stands somewhere else each time. The marks out of 10 (below) don't compare them by depth either.

## A mark for every rep (`RepJudge`), asked by ANWAR on 29 December 2026
Every rep starts at 10 and loses points only for something that was seen. It is marked once, when it is done, and keeps its mark. Points that were taken off, at most:

| Fault | Costs from | Most, at |
|---|---|---|
| Shorter than the longest reps before it (second longest from the fourth rep on) | 0 to 12%: up to 0.4 | 4.4 at 45% |
| Arms stayed bent (moves that lock the elbow) | straightest under 155° | 2.5 at 115° |
| Not deep enough (squats, pistols, lunges) | knee over 110° | 2.0 at 140° |
| Hips hung down / too high (push-ups) | 8% of the body off the line | 2.5 / 2.0 at 18% |
| Body swung | hips to and fro under the hands by more than 0.2 of the body (pull-ups, dips) | 2.0 at 0.45 |
| Legs helped | legs moved by more than 40° (pull-ups, dips) | 2.0 at 90° |
| Dropped instead of lowered | under 0.45 s down | 1.5 at 0.25 s |
| One side went further (from the front) | 4% of the body | 1.5 at 10% |

- **Every mark explains itself** (`RepWhy`). Tap one, live, before saving or in the history: the sum (10 − 1.5 − 1.4 = 7.1), and for everything that was looked at what the camera measured, the rule, the points, and what to do next time. What was fine and what nobody could see is listed too. The weakest rep is open at once in the history. Kept as a short text a rep, such as `S21:15 A180:0 L14:14 F770:0`.
- What the camera can't see from where it stands costs nothing, and the page names it: "Not judged, because the camera could not see it from there".
- **The points are a choice of Claude.** Only the 12% for depth and the 8% for hips come from the spread of real people above. The others stand well away from what one camera can mistake. No coach has compared the marks with their own. It is a help for training, not an official judge: no Elo, no points in a match, and the count never changes.
- Holds, and moves whose way isn't measured, get no mark.
- Speed in m/s needs the athlete's height: one body length (shoulder, hip, knee, ankle) is taken as 78% of it. Without a height the page shows no m/s. Slower on the way up at the end of a set is a sign of a hard set: in pull-ups, the loss of speed follows the share of the possible reps already done (R² 0.88, [study](https://rio.upo.es/entities/publication/aa878d47-664f-4a4d-9e4f-0f1bc4d8ecc1/full)).
- In a normal workout filmed by the camera, the marks show for the exercises `SetWatch` can read.

## The movement print (`MovementPrint`, `LiveTrace`)
- Live: the angle of every joint in steps of 5° (faded when the joint is hard to see) and the way of the shoulders over the last 3.5 s. These angles are what the picture shows, not a measurement: see "How far off" above.
- After a set: each rep is one line that starts at the top and goes around once, in four rings (knee, hip, shoulder, elbow), 16 points a rep, 24 reps at most. In the middle, the best rep as a figure. The colours come from the athlete's own style and eyes. It is drawn once and moves only when tapped.
- Kept as text with the set, 1.4 to 1.7 kB: the 24 newest and the best of each move. It holds angles and a stick figure, never a picture.

Ideas looked at, none copied: the marks beside a pull-up video ([post](https://www.instagram.com/p/Dhf1X28KxkP/)), the motion sculptures of [MoSculp](https://hcie.csail.mit.edu/research/mosculp/mosculp.html).

## Money, as ANWAR approved it on 26 December 2026
1. Counting stays free.
2. **Event Organizer Pass**: the phone counts for every athlete at an event, like a judge. Built (`JudgeScreen`), free until there is a way to be paid.
3. **ESF Pro**: the history and the form analysis of Free Flow sets. Built (`FlowHistoryScreen`). Pro stays hidden in the first free version, where the page is open to everyone.
