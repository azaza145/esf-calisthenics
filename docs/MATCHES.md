# Matches: points, judge, proof

Code: `core/domain/arena` (rules), `ArenaScreen.kt`, `Codes.kt` (app), `QrScanner.kt` (feature/assessment). Tests: `V38ArenaTest`.

## Points
One rep, or 3 seconds of a hold, is worth 1, 2, 4 or 7 points (Beginner to Legend), half more for a skill, and once more for each 60 kg of added weight. Then, in this order:

| What | Effect |
|---|---|
| Technique, marked by the judge | 100, 90 or 70 % |
| Range, marked by the judge | 100 or 80 % |
| Chaining: another exercise within 10 s | + 10 % for each set in a row, up to + 50 %. Rejected sets and sets of 0 carry nothing |
| Rest longer than the match allows | − 1 % for every 3 s, never below half |
| Judge's points | at most as many as the set is worth, with a reason |

Rest runs from the last counted rep to the first one of the next set. These values are choices, not measured with athletes yet. Payment must never appear in this file's table.

## Decisions
Approving as counted needs no reason. Rejecting, changing points, changing the count, doing a set again and changing an earlier decision do. The text goes into the log. Each log line holds the SHA-256 of the line before, so a line can't be changed, added or removed without a trace. The end of the log is in every signed result.

## Codes
`ESF1/<kind>/<fields>/<public key>/<signature>`, ECDSA on P-256 with SHA-256. The private key is made in Android's key store at first use and never leaves it.

| Kind | Holds |
|---|---|
| `P` passport | number, name, level, Elo, verified or not, judged matches and wins, time |
| `J` judge key | match, rules, the one judge phone it is for, time. Valid for 7 days |
| `R` result | athlete, match, points, rank, judge, end of the log, sets, and the judge key when the judge isn't the organizer |

No age, height, weight or photo is in a code.

## What a signature proves, and what it doesn't
It proves which phone wrote the code and that nobody changed it. It doesn't prove that a judge is honest, that the name is real, or that the level in a passport was earned: the app says "verified on their phone". The key first seen for a passport number counts; a new phone means a new key, and the athlete is then added by name. Without a server nobody can take back a key or stop somebody from changing the app itself.

## Not there
- Counting two athletes at once with one camera.
- Paying a judge inside the app: there is no payment yet (`docs/MONETIZATION.md`). If it comes, it pays for the judge's time and never touches the points.
