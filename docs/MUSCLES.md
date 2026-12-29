# Next Move and the 3D muscles

ANWAR asked for it on 26 December 2026: an analysis "like chess" with the next steps, the secrets, the muscle to focus on and how to feel it, a muscle chosen on a 3D anatomy seen from several sides, and every muscle by name with its advantages, drawbacks, flexibility, facts and limits, for the paid version. The name **Next Move** is Claude's choice: chess, and movement.

| What | Where |
|---|---|
| The rules of the analysis | `core/domain/.../body/NextMove.kt`, tested in `V35NextMoveTest` |
| What each exercise works | `MuscleWork.kt`: for all exercises of the library and the Free Flow names |
| The 102 muscles in words | `Anatomy.kt`, `AnatomyUpper.kt`, `AnatomyLower.kt` |
| Secrets with their studies, the wake-up drill | `MuscleSecrets.kt` |
| The 3D body: file, camera, touch | `MuscleMesh.kt`, `V35MuscleMeshTest`; drawn by `Muscle3D.kt` and `MuscleGl.kt` in `core/avatar3d` |
| The flat body, for cards and phones without 3D | `FlatBody.kt`, `MuscleMap.kt` |
| Pages | `NextMoveScreen.kt` (route `hub_next_move`), `MuscleAtlasScreen.kt` (route `hub_muscles`) |
| How the 3D body is made | `tools/anatomy/README.md` |

It opens from Home (under the training of the day), from the Hub and after each workout. The choices of the athlete (goal, up to 3 muscles, a skill) are `focus` in `growth.json`.

## How it counts
Everything comes from the log on the phone: workouts, level tests, Free Flow sets. Suspicious workouts don't count.

- **Sets.** The main muscles of an exercise get 1 set for a hard set, its helpers 0.5, its stabilisers 0.25. The half for helpers is the way of counting that explained growth and strength best over 67 studies (Pelland 2024). A round below half of the athlete's best, or conditioning, counts half: our estimate.
- **A good week.** 16 teams of muscles, 3 to 5 sets for a beginner, up to 2.2 times that for a Legend. Our choice, on the low side: more sets help, each one less than the one before (Pelland 2024). The *position* is the share of those sets done in the last 7 days, over all teams.
- **Recovery.** 7 hard sets empty a muscle, half of it is back after 24 hours, and it does the main work again from 45%. **An estimate of ours**, not a measurement: real recovery depends on sleep, age and the exercise. The app says "about".
- **Marks.** For each exercise of a workout: `!!` a new best round or weight, `!` the most ever in one workout, `✓` the target done, `▤` first time, `?!` short of the target or done with a tired muscle, `?` under 75% of the target. *Accuracy* is the share of the targets that was done.
- **Best moves.** Out of the exercises that fit the level, the equipment, sore joints and age, the three that win most: what the week still misses, then the chosen muscles (always first when they are ready), the muscles of the chosen skill, and classics before rarities. Never a move whose main muscles are tired. Moves that need their technique first (muscle-ups, flips) only for those who have done them. An athlete who hasn't said what they train with gets floor, bar, parallel bars, bench and wall.
- **"Play this line"** is a workout they chose themselves: XP, never Elo.

## Sources
Read on 26 December 2026. Numbers in the app come from these and nowhere else.

| Said in the app | Source |
|---|---|
| Attention raises muscle activity up to about 60% of the maximum, not at 80% | Calatayud 2016, 18 trained men, https://pubmed.ncbi.nlm.nih.gov/26700744/ |
| Squeezing: biceps +12.4% against +6.9% in 8 weeks, thighs the same | Schoenfeld 2018, 30 untrained students, https://www.lookgreatnaked.com/blog/the-mind-muscle-connection-a-key-to-maximizing-growth/ |
| Thinking of the movement makes stronger at once (SMD 0.34); over weeks no clear difference overall | Grgic 2021, https://pmc.ncbi.nlm.nih.gov/articles/PMC8622562/ |
| Helpers count half; more days help strength, hardly size; each extra set helps less | Pelland 2024, 67 studies, 2,058 people, preprint, https://sportrxiv.org/index.php/server/preprint/view/460 |
| Tendons answer to loads above 70% | Bohm 2015, 27 studies, https://pmc.ncbi.nlm.nih.gov/articles/PMC4532714/ |
| 5 minutes of stretching a week over 5 days | Thomas 2018, 23 studies, https://pubmed.ncbi.nlm.nih.gov/29506306/ |
| Flexibility sessions: longer holds are for lasting change; no promise about posture, recovery or injuries | Agreement of international researchers, 2025, https://pubmed.ncbi.nlm.nih.gov/40513717/ and its press release https://www.eurekalert.org/news-releases/1110660 (read on 28 December 2026, not the whole paper). They advise at least 3 times 120 s for each muscle; our sessions have 3 holds of 30 to 60 s, which is our own choice |
| Ring dips against bar and bench dips | McKenzie 2022, https://pmc.ncbi.nlm.nih.gov/articles/PMC9603242/ |
| Step-ups and the glutes | Krause Neto 2020, 16 studies, https://pmc.ncbi.nlm.nih.gov/articles/PMC7039033/ |
| Nordic curls: 51% fewer hamstring injuries | Van Dyk 2019, 15 studies, 8,459 athletes, https://bjsm.bmj.com/content/early/2019/02/26/bjsports-2018-100045.long |
| Working at long muscle length: mixed results | Wolf 2025, 8 studies, https://pmc.ncbi.nlm.nih.gov/articles/PMC12869050/ |
| Muscles of the planche | Rosaci 2025, 7 gymnasts, https://pmc.ncbi.nlm.nih.gov/articles/PMC12097699/ |
| Muscles of the pull-up | Snarr 2017, 15 people, https://pmc.ncbi.nlm.nih.gov/articles/PMC5548150/ |
| Push-up variations | Kowalski, review, https://pmc.ncbi.nlm.nih.gov/articles/PMC9121296/ |
| Size of the arm and shoulder muscles | Holzbaur 2007, 10 people |
| Muscles lost with age | Naruse 2023, https://pmc.ncbi.nlm.nih.gov/articles/PMC10069966/ |

The jobs, places and stretches of the muscles are general anatomy. Which muscle works how much in an exercise without a study (most of them) is our estimate from the movement.

## Limits
- **No trainer, physiotherapist or doctor has checked the texts.** The app says that it is no medical advice.
- Feeling a muscle is no treatment, and "weak" in the app means trained little, not a diagnosis.
- The 3D body is one adult man. It is not the body of the athlete, and it has no skin or fat.
- One set of a hold counts like one set of repetitions.

## Free and Pro
`ProFeature.NEXT_MOVE`. Without Pro: the 3D body, all names, what each muscle does, and the position of the week. With Pro: best moves, marks, balance, what stopped growing, secrets, and for each muscle the rest of its page, its numbers, its drill and its workout. Open to everyone until Pro is sold.
