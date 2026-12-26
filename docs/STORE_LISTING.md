# Play Store listing (draft)

Checked against the code and Google's [metadata rules](https://support.google.com/googleplay/android-developer/answer/9898842) on 25 December 2026. Google refuses capital-letter headings, emojis and ranking claims, so keep them out.

## To fill in (ANWAR)
| Field | Value |
|---|---|
| Public developer name | [DEVELOPER NAME] |
| Public contact email | [CONTACT EMAIL] |
| Privacy policy address | [PRIVACY URL] |

## App name (30 max)
ESF Calisthenics: Rank Up  _(25)_

## Short description (80 max)
Test your level, train smart circuits, climb the Elo ranks and unlock skills.  _(77)_

## Full description (4000 max)
How strong are you, really?
ESF Calisthenics tests your bodyweight strength, places you as Beginner, Intermediate, Advanced or Legend, and rates you like a chess player, with Elo.

Honest testing
• Seven tests: pull-ups, dips, push-ups, pistol squats, L-sit, hollow hold and burpees.
• Your level is verified only when you prove it live: camera, motion sensors, tap counter or timer.
• Clear rules before every test, a form check after it, and a flag on results that look impossible.

Training that adapts
• Strength, Endurance and Hybrid circuits for your level, your weak points and what you did last time.
• Pick your equipment: floor, bar, parallel bars, rings, bands and more, with or without added weight.
• Age, height and weight are optional. They fit the exercises and rests to you.
• 289 moves in the library. See how a move is done, by your 3D athlete or a drawn figure, before you choose it.
• Special training for tendons, explosive power, coordination and freestyle.
• Daily quests, weekly gates and your own circuits.
• Sore wrist, elbow or shoulder? One tap, and your workouts go easy on it.
• Injured or ill? Pause your training and keep your streak.

Compete
• Elo ranking, duels and weekly tournaments against simulated rivals.
• Events with your friends: pick a test and a place, send the invitation, compare results. Together in one place, one phone judges everyone.
• A world map of outdoor workout parks. Your approximate location is optional.
• See how close you are to 24 official and community calisthenics records.

Skills
• 48 skills with a training path for each, fitted to your equipment: muscle-up, front lever, human flag, planche and more.
• Six mastery grades, from Unlocked to Legendary.
• One skill stays hidden until you reach Legend.

Your athlete
• A 3D athlete with its own face, hair and clothes, realistic or anime style. Its body follows your real scores.
• An athlete passport with your level, your number and, if you like, your own photo.
• Share your passport, your athlete card or a short vertical clip, and challenge friends with a link.

Free, with no ads and no account. Training works offline. We have no servers: your profile, history and videos stay on your phone, unless you share them or your phone's own backup is on.

Not medical advice. Stop if you feel pain. Not affiliated with any record organisation.

## Pictures
| Slot | Google's rule | State |
|---|---|---|
| Phone | 2 to 8, 1080 px or more | 8 made on 23 December, in the project files, `play-store/`. **Picture 2 shows an old workout screen.** New ones are made together with the film ANWAR asked for on 25 December; the five tabs stay. |
| 7-inch tablet | Optional, 4 or more, 9:16, 1080 px or more | `tablet_7_*.png` |
| 10-inch tablet | Optional, 4 or more, 16:9, 1080 px or more | `tablet_10_*.png` |
| Banner | 1024×500 | Made |
| Icon | 512×512 | Made |

Tablet pictures are not required, but the app supports tablets and Google recommends them. They are plain app screens, because Google asks for no added text on large screens. GitHub takes them on every pull request (`tablets` in `.github/scripts/walk.py`, branch `ci-screens`). To remake them after a design change, take the newest ones and run `.github/scripts/store-pictures.py`.

Source for the picture rules: https://support.google.com/googleplay/android-developer/answer/9866151
