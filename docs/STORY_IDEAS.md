# Story ideas: solo levelling and detective mysteries

Two anime inspire this part of the app: *Solo Leveling* (a System that turns daily training into levels) and *Detective Conan* (cases where every detail has a reason). We borrow the game ideas only. Names, characters, art and story text are our own.

## Built

| Idea | From | What it is | Why it's here |
|---|---|---|---|
| **Daily quest** | Solo Leveling | Four moves without equipment, sized from the athlete's tests. +50 XP, +10 gems, no Elo. | A small clear goal every day, even without a bar |
| **Comeback quest** | The penalty zone | Miss one day and the next quest is half size and saves the streak | The original punishes a missed day. Extra exercise as punishment risks injury and makes people quit. |
| **Status window** | Stat points | Strength, Stamina, Control, Will, Insight, each with its reason | Nothing to hand out: numbers come from tests and habits, so they stay honest |
| **Case of the week** | Detective Conan | A training mystery with 3 suspects and 4 clues. The solution says what happened, why, and what to do. | Curiosity brings people back, and each case teaches one training lesson |
| **One clue per training day** | Conan's clue hunt | A cleared quest or an unflagged workout finds a clue; 2 are needed to accuse | Links the story to training on several days, not one long session |
| **Gates** | Dungeon gates | Three weekly gates around the athlete's level: two stages, then a boss fought over 5 rounds. Clear = every target within 30 minutes. XP and gems, no Elo. | Makes hard circuits feel like an event |
| **Shadow squad** | The shadow army | Beating an old best makes that past self join; beating it again promotes it | Makes progress visible, and it can't be bought |
| **Your own case** | Detective Conan | The detective reads the workout log and names the most likely cause of a plateau, with the athlete's own numbers | The most useful one: it answers "why am I stuck?" |

| **Your arc, Ten Seconds, Your chapter, Comebacks, Inside you, The Yard** | A study of 31 training animes (`docs/ANIME_STUDY.md`) | Six pages under "Your saga" in the Hub | The part of a training story that is true: a goal with a day, small daily work, getting back up |

Code: `core/domain/.../story/`, `hub/StoryScreens.kt`. State: `GrowthState.story`.

## Next candidates

| Idea | From | What it is | Why |
|---|---|---|---|
| **Class trial** | The job-change quest | A hard test that unlocks a title for the athlete's archetype | A long-term goal between tiers |
| **The rival in the dark** | Conan's long mystery | A hidden rival whose identity is revealed over a season | A reason to finish the season |

## Limits
- There are 6 cases, so they repeat after 6 weeks.
- "Your own case" only checks breaks, rest, target size and routine. Sleep, food and technique are not in the log, and the app says so.
- Quest sets are self-reported. That is why they never change Elo.
