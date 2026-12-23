"""Prints the CI athlete as an elite inventor: four steady weeks up to today, mastered moves, a move of their own."""
import json
import time

DAY = 86_400_000
today = int(time.time() * 1000) // DAY
a = json.load(open(".github/fixtures/athlete.json"))
moves = ["pushup", "wide_pushup", "diamond_pushup", "decline_pushup", "incline_pushup", "bench_dip", "bar_dip", "pullup", "chinup",
         "air_squat", "lunge", "calf_raise", "own_move"]


def workout(ago):
    items = [{"exerciseId": m, "name": m, "unit": "REPS", "target": 60, "total": 60, "bestRound": 30} for m in moves]
    return {**a["workouts"][0], "id": f"e{ago}", "atMillis": (today - ago) * DAY, "items": items}


a.update(
    name="CI Elite", tier="ADVANCED", rating=1720, peakRating=1720, totalXp=9000,
    unlockedSkills=[{"skillId": "muscle_up", "value": 3, "atMillis": 0}],
    customExercises=[{"id": "own_move", "name": "Comet dip", "domain": "PUSH", "unit": "REPS", "cue": "Dip, turn the hips and press out", "custom": True}],
    workouts=[workout(d) for d in range(28) if d % 7 < 4],
)
print(json.dumps(a))
