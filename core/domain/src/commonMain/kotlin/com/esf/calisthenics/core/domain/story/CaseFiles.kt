package com.esf.calisthenics.core.domain.story

import com.esf.calisthenics.core.domain.OpenEdition
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.growth.Weekly
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.CaseProgress
import com.esf.calisthenics.core.model.GrowthState

/** A suspect is a training mistake, never a person. [alibi] explains why it is innocent when wrongly accused. */
data class Suspect(val id: String, val name: String, val alibi: String)

data class TrainingCase(
    val id: String,
    val title: String,
    val scene: String,
    val suspects: List<Suspect>,
    val culprit: String,
    /** Four clues, from vague to decisive. */
    val clues: List<String>,
    val what: String,
    val why: String,
    val fix: String,
)

/**
 * One mystery a week. The clues are earned by training (one per training day), and the solution always
 * explains what happened, why, and what to do about it in the athlete's own sessions.
 * All cases and characters are original to ESF.
 */
object CaseFiles {
    const val CLUES = 4
    const val CLUES_TO_ACCUSE = 2
    const val GEMS = 20
    const val MIN_XP = 20

    val all = listOf(
        TrainingCase(
            "vanished_pullups", "The Vanished Pull-ups",
            "On Monday, Mara did 10 strict pull-ups. On Thursday she stopped at 6, and she swears nothing changed. Four reps are missing.",
            listOf(
                Suspect("back", "A tired back", "Her rows matched her best that same day. A tired back would have slowed those too."),
                Suspect("grip", "A tired grip", ""),
                Suspect("food", "A skipped lunch", "She ate the same lunch at the same time on both days."),
            ),
            "grip",
            listOf(
                "Her lunch was the same on Monday and Thursday.",
                "Right after the pull-ups, her rows with a wide, easy handle matched her best.",
                "The chalk marks show her hands sliding toward her fingertips from rep 4.",
                "Her log for Wednesday evening: five long dead hangs, \"until I fell off\".",
            ),
            "Her grip gave out before her back did.",
            "Wednesday's long hangs tired her forearms, and one night was not enough to recover. The bar slipped while her back still had reps left.",
            "Put long hangs after your pulling session, not the evening before it.",
        ),
        TrainingCase(
            "silent_plateau", "The Silent Plateau",
            "Idris has been stuck at 30 push-ups for six weeks. He trains three times a week and never misses a session.",
            listOf(
                Suspect("sleep", "Bad sleep", "He sleeps eight hours, and has for months."),
                Suspect("form", "Sloppy form", "A training partner filmed him: every rep was full range."),
                Suspect("routine", "The same routine", ""),
            ),
            "routine",
            listOf(
                "His sleep tracker shows eight hours a night.",
                "The video shows full-range reps with a straight body.",
                "He says the last set \"feels easy now\".",
                "His log: 3 × 20 push-ups. Every session. For six weeks.",
            ),
            "His body had already adapted to the work.",
            "3 × 20 was hard in week one, so it made him stronger. After that nothing asked for more, so nothing changed.",
            "When every set feels easy, add reps, slow the lowering, or move to a harder variation.",
        ),
        TrainingCase(
            "minute_two", "The Two-Minute Collapse",
            "Lena wanted 60 burpees in three minutes. She flew through the first minute, then almost stopped. Final count: 55.",
            listOf(
                Suspect("pace", "The opening pace", ""),
                Suspect("legs", "Weak legs", "The day before, she set a personal best on squats."),
                Suspect("warmup", "No warm-up", "The gym camera shows a full ten-minute warm-up."),
            ),
            "pace",
            listOf(
                "The gym camera shows her warming up for ten minutes.",
                "The day before, she beat her squat record.",
                "Her count per minute: 28, then 16, then 11.",
                "A week later she tried 20, 20, 20. She finished with 60.",
            ),
            "She spent her energy in the first minute.",
            "Starting far above a pace she could hold tired her early, and the slow minutes cost more reps than the fast one gained.",
            "Divide your goal by the minutes and start at that pace. Speed up only in the last 30 seconds.",
        ),
        TrainingCase(
            "falling_handstand", "The Falling Handstand",
            "Tomas can hold a handstand against the wall for a minute. Away from the wall he falls after two seconds, every time.",
            listOf(
                Suspect("shoulders", "Weak shoulders", "One minute on the wall proves his shoulders can hold him."),
                Suspect("hands", "Sleeping hands", ""),
                Suspect("floor", "A slippery floor", "His palms never moved. The floor held perfectly."),
            ),
            "hands",
            listOf(
                "His wall handstand lasts 60 seconds with straight arms.",
                "Palm prints on the floor: sharp, no sliding.",
                "He always falls the same way: over, onto his back.",
                "In the photo his fingers are lifted off the floor. When he pressed them down, he held nine seconds.",
            ),
            "Nobody was steering.",
            "In a handstand the hands do the job the feet do when you stand. When you tip over, pressing the fingertips pushes you back. His fingers were in the air.",
            "Spread your fingers and press the fingertips whenever you feel yourself tipping over.",
        ),
        TrainingCase(
            "stolen_strength", "The Stolen Strength",
            "Every Monday, Kofi is strong. By Friday he loses a third of his dips. Someone is stealing his strength, a little each day.",
            listOf(
                Suspect("order", "The exercise order", "The order is the same every day, and Monday always goes well."),
                Suspect("rest", "Missing rest days", ""),
                Suspect("bars", "Different dip bars", "He uses the same bars all week."),
            ),
            "rest",
            listOf(
                "Same bars, same station, all week.",
                "The exercise order never changes, and Mondays are great.",
                "Dips to failure on Monday, Tuesday, Wednesday, Thursday and Friday.",
                "He was away for two days. When he came back, every rep was back too.",
            ),
            "He trained the same muscles again before they had recovered.",
            "Training makes you tired first and stronger later, during rest. With hard dips every day, the tiredness piled up faster than he could recover.",
            "Leave about two days between hard sessions for the same muscles, and train something else in between.",
        ),
        TrainingCase(
            "short_reps", "The Case of the Extra Twelve",
            "Yuna jumped from 18 to 30 dips in one week. At the competition the judge counted 17. Twelve dips never existed.",
            listOf(
                Suspect("nerves", "Competition nerves", "She was calm, and her pull-ups that day matched training."),
                Suspect("judge", "A strict judge", "Three other athletes got exactly the number they expected."),
                Suspect("depth", "Shrinking depth", ""),
            ),
            "depth",
            listOf(
                "The judge's counts matched what every other athlete expected.",
                "Her pull-ups at the competition were as good as in training.",
                "The big jump came the week she started racing a friend.",
                "Side-view video from that week: her shoulders stop well above her elbows.",
            ),
            "Her reps had become shorter.",
            "Racing for a higher number, she cut the depth a little each session. Half a dip is much easier, so the count grew while her strength stayed the same.",
            "Film one set a week from the side. Count only the reps you would accept from a rival.",
        ),
    )

    /** Everyone gets the same case in the same week; the six cases come round in order. */
    fun forWeek(week: Long): TrainingCase = all[week.mod(all.size.toLong()).toInt()]

    fun progress(g: GrowthState, week: Long): CaseProgress = g.story.cases[week] ?: CaseProgress()

    /** One clue per training day this week: a cleared Daily Quest or a workout that was not flagged. */
    fun cluesFound(a: Athlete, g: GrowthState, week: Long): Int {
        if (OpenEdition.on) return CLUES
        val workouts = a.workouts.filterNot { it.suspicious }.map { it.atMillis / DAY_MS }.filter { Weekly.weekIndex(it) == week }
        return (DailyQuest.clearedThisWeek(g, week) + workouts).size.coerceAtMost(CLUES)
    }

    /** Solving with fewer clues is worth more; each wrong accusation costs 20 XP. */
    fun xpFor(clues: Int, wrong: Int): Int = (40 + 20 * (CLUES - clues) - 20 * wrong).coerceAtLeast(MIN_XP)

    fun accuse(a: Athlete, g: GrowthState, week: Long, suspectId: String): GrowthState {
        val case = forWeek(week)
        val p = progress(g, week)
        val clues = cluesFound(a, g, week)
        if (p.solved || clues < CLUES_TO_ACCUSE || suspectId in p.wrong || case.suspects.none { it.id == suspectId }) return g
        val correct = suspectId == case.culprit
        val next = if (correct) p.copy(solved = true, xp = xpFor(clues, p.wrong.size)) else p.copy(wrong = p.wrong + suspectId)
        return g.copy(
            gems = g.gems + if (correct) GEMS else 0,
            story = g.story.copy(cases = g.story.cases + (week to next)),
        )
    }
}
