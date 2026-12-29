# Doc Kairo, the companion

Who he is, why he behaves as he does, and how to change him.

## What he is

A character with a room in the app, The Loft. He trains at the athlete's level, plans with them, answers questions and tells his story.
He is an original character. His words are written by hand in `KairoTalk`, `KairoCoach`, `KairoDay` and `KairoStory` and filled with the athlete's own log.
There is no server and no language model, so he works offline, nothing leaves the phone, and he can't invent an answer. The price: he doesn't understand everything, and he says so.
The app always says that he is a character and not a doctor (`Kairo.NOTE`).

## What research shaped him

| Finding | What he does | Source |
|---|---|---|
| People with a coach that asks and doesn't prescribe felt more capable. They didn't move more than people with the same app without the coach. Unasked advice was what spoiled a plain language model | Asks "How do you feel?" before every plan, and every offer can be left | Bloom, 54 people, 4 weeks ([Stanford news, 2026](https://news.stanford.edu/stories/2026/04/ai-health-coach-mindset)) |
| A virtual partner should show effort, keep a human pace and stay near the level of the person | His last reps get slower, and he stops at the athlete's own number | Excero, 280 people recruited ([arXiv 2602.01918](https://arxiv.org/html/2602.01918v1), read in part) |
| Repetition and exaggerated praise put people off | One short line per round, no strings of exclamation marks, never the same line twice in a row | 12 interviews ([arXiv 2508.12388](https://arxiv.org/html/2508.12388v1)) |

These are studies of other apps. Nobody has measured yet whether Kairo makes people train more.

## Rules for his words

1. Never about a body, a weight or food amounts. He sends those questions elsewhere.
2. Never guilt. A missed week gets "I left everything where it was".
3. Pain: stop, make the workouts go around it, see a doctor. A crisis or an emergency: a real person, and nothing else on the page.
4. No Elo from his plans, and his story and friendship can't be bought.
5. New lines come in threes, so that `fresh` has something to choose from.

## How it works

- `KairoSet` is the clock of one set. The 3D body, the drawn figure and the number all read it.
- `KairoStage` shows him. He stands still until the 3D is there. Phones without 3D see the drawn figure and his portrait.
- `loft(light)` has the colours of the room. The walls are 5.4 m from the middle, so the camera always stays inside.
- What he remembers is `KairoState` in `growth.json`. What the athlete types is never stored.
- After a change run `V36KairoTest`.

## What he says about form

After a Free Flow set, and after a set that the camera counted in a workout, he says one thing (`KairoCoach.watched`). `SetWatch` reads the same picture as the counter. It gives nothing when it saw fewer than 4 reps or less than 70% of the set, and then he doesn't speak about form.

## Not proven

His plans and answers were read by Claude only, not by a trainer or a physiotherapist.
