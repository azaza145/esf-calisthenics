# Play Store listing

Checked against the code and Google's [metadata rules](https://support.google.com/googleplay/android-developer/answer/9898842) on 29 December 2026 (PR 61). Google refuses capital-letter headings, emojis and ranking claims, so keep them out.

## Public details
| Field | Value |
|---|---|
| Public developer name | ESF Calisthenics |
| Public contact email | The one in `PRIVACY_POLICY.md`, chosen by ANWAR on 29 December |
| Privacy policy address | https://github.com/azaza145/esf-calisthenics/blob/main/docs/PRIVACY_POLICY.md (only while the repository is public) |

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
• New to training? Start with a 2-minute workout and take the test later.

Training that adapts
• Strength, Endurance and Hybrid circuits for your level, your equipment and what you did last time.
• 307 moves. Your 3D athlete shows how a move is done before you choose it.
• The phone counts your reps with the camera, in your pocket or by taps, and tells you when it isn't sure.
• Free Flow: just move. The camera recognises 18 exercises and 7 holds and counts them.
• Choose your training days. Rest days never break your streak.
• Sore wrist, elbow or shoulder? One tap, and your workouts go easy on it. Injured or ill? Pause and keep your streak.

Read your training like chess
• Next Move looks at your last workouts and suggests your three best moves, with the reason.
• 102 muscles in 3D to turn, touch and understand.
• Doc Kairo, a training companion with his own 3D room, plans a session for how you feel and trains with you.

Compete
• Elo ranking, duels and weekly tournaments against simulated rivals.
• Matches and events with friends: one phone counts, a judge decides, and the rules are open.
• Friends and clubs that share their training by message, without an account.
• Weekly Gates with four opponents of their own.
• See how close you are to 24 official and community calisthenics records.

Skills
• 48 skills with a training path for each: muscle-up, front lever, human flag, planche and more.
• Six mastery grades, from Unlocked to Legendary. One skill stays hidden until you reach Legend.

Your athlete
• A 3D athlete with its own face, hair and clothes, realistic or anime style.
• An athlete licence with your level, your records and, if you like, your own photo.
• A world map of outdoor workout parks. Your approximate location is optional.

Free, with no ads and no account. Training works offline. We have no servers: your profile, history and videos stay on your phone, unless you share them, save a backup or your phone's own backup is on. In camera mode your video never leaves the phone; Google's camera library sends Google numbers about its own use.

Not medical advice. Stop if you feel pain. Not affiliated with any record organisation.

## Pictures
| Slot | Google's rule | State |
|---|---|---|
| Phone | 2 to 8, 1080 px or more | 8 in the dark colours Mystery, made on 29 December by `tools/store/pictures.py`, in the project files, `play-store/phone/` |
| 7-inch tablet | Marked as required in ANWAR's Play Console (1 January 2027), 4 or more, 9:16, 1080 px or more | `tablet_7_*.png` |
| 10-inch tablet | The same, 4 or more, 16:9, 1080 px or more | `tablet_10_*.png` |
| Banner | 1024×500 | Made |
| Icon | 512×512 | Made |

Tablet pictures are needed: the Play Console marked both sizes with a star. They are plain app screens, because Google asks for no added text on large screens. GitHub takes them on every pull request (`tablets` in `.github/scripts/walk.py`, branch `ci-screens`). To remake them after a design change, take the newest ones and run `.github/scripts/store-pictures.py`.

Phone pictures: "Run workflow" with `store` photographs the app with the 3D athlete (`.github/scripts/store-screens.py`, pictures `store_*.png` on `ci-screens`), then run `tools/store/pictures.py`.

Source for the picture rules: https://support.google.com/googleplay/android-developer/answer/9866151
