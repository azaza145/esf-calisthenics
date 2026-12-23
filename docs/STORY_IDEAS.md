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

Code: `core/domain/.../story/`, `hub/StoryScreens.kt`. State: `GrowthState.story`.

## Next candidates

| Idea | From | What it is | Why |
|---|---|---|---|
| **Gates** | Solo Leveling | Timed dungeon workouts in stages with a boss set at the end | Makes hard circuits feel like an event |
| **Shadow squad** | Solo Leveling | Beat your own old record and that past self joins your squad | Makes progress visible |
| **Class trial** | The job-change quest | A hard test that unlocks a title for the athlete's archetype | A long-term goal between tiers |
| **Your own case** | Detective Conan | The detective reads the athlete's log and explains a real plateau | The most useful one; needs a few weeks of logged workouts |
| **The rival in the dark** | Conan's long mystery | A hidden rival whose identity is revealed over a season | A reason to finish the season |

## Limits
- There are 6 cases, so they repeat after 6 weeks.
- Quest sets are self-reported. That is why they never change Elo.
