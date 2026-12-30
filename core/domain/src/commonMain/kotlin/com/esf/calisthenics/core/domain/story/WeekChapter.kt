package com.esf.calisthenics.core.domain.story

import com.esf.calisthenics.core.domain.growth.Season
import com.esf.calisthenics.core.domain.records.WorldRecords
import com.esf.calisthenics.core.domain.skills.SkillCatalog
import com.esf.calisthenics.core.domain.skills.SkillPictograms
import com.esf.calisthenics.core.domain.training.TrainingWeek
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.DuelOutcome
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.WorkoutRecord

/** One picture of the page. */
data class ChapterPanel(
    val kind: Kind,
    /** The caption: at most [WeekChapters.MAX_WORDS] words. */
    val line: String,
    /** The same moment in a full sentence, for the text under the page and for screen readers. */
    val said: String,
    /** The epoch day it happened. */
    val day: Long,
    /** 0 to 23: decides the sky. */
    val hour: Int,
    /** 1 quiet to 3, the key moment. Exactly one panel of a page has 3. */
    val importance: Int,
    /** An exercise or skill id that has a drawing. */
    val moveId: String? = null,
    /** The number to draw large, with its unit: "12 reps". */
    val big: String? = null,
) {
    enum class Kind { OPENING, EFFORT, TURN, REST, CLOSING }
}

/** One training week told as a manga page. */
data class WeekChapter(
    /** Their nth week with training. */
    val number: Int, val title: String, val weekStartDay: Long, val panels: List<ChapterPanel>,
    /** The week isn't over: the page can still change. */
    val running: Boolean,
) {
    /** "14 to 20 Sep 2026". */
    val dates: String get() {
        val (y, m, d) = Season.civil(weekStartDay)
        val (y2, m2, d2) = Season.civil(weekStartDay + 6)
        return "$d${if (m != m2) " " + MONTHS[m - 1] else ""}${if (y != y2) " $y" else ""} to $d2 ${MONTHS[m2 - 1]} $y2"
    }

    private companion object { val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec") }
}

/**
 * Tells a week with nothing but what the athlete's history holds, by fixed rules: the same week always gives the same page.
 * A week only looks at itself and at the weeks before it, so a later record never rewrites an old chapter.
 * One exception: only the last 60 cleared quests are kept, so a very old week can lose that panel.
 * Rushed sessions are left out, as in [Achievements].
 */
object WeekChapters {
    const val MAX_WORDS = 8
    private const val DAY_MS = 86_400_000L
    /** Days without training before a week counts as a return. */
    private const val AWAY = 14L

    /** One result that can be beaten. [key] is the same for the same thing measured in different places. */
    private class Mark(val key: String, val name: String, val unit: MeasureUnit, val value: Int, val loadKg: Double, val at: Long, val moveId: String?, val oneGo: Boolean)
    private class Turn(val rank: Int, val at: Long, val line: String, val said: String, val moveId: String?, val big: String?)

    /** The first days (Mondays) of the weeks that have a chapter, newest first. [offsetMillis]: local time minus UTC at a moment. */
    fun weeks(athlete: Athlete, growth: GrowthState, today: Long, offsetMillis: (Long) -> Int = { 0 }): List<Long> =
        moments(athlete).map { monday(day(it, offsetMillis)) }.distinct().sortedDescending()

    fun of(athlete: Athlete, growth: GrowthState, weekStartDay: Long, today: Long, offsetMillis: (Long) -> Int = { 0 }): WeekChapter? {
        fun dayOf(at: Long) = day(at, offsetMillis)
        fun hourOf(at: Long) = (at + offsetMillis(at)).mod(DAY_MS).div(3_600_000L).toInt()
        val week = weekStartDay until weekStartDay + 7
        val all = moments(athlete)
        val here = all.filter { dayOf(it) in week }
        val first = here.minOrNull() ?: return null
        val days = here.map(::dayOf).distinct().sorted()
        val earlier = all.map(::dayOf).filter { it < weekStartDay }.distinct().groupBy(::monday)
        val running = today < week.last + 1
        val workouts = athlete.workouts.filter { !it.suspicious && it.atMillis > 0 && dayOf(it.atMillis) in week }.sortedBy { it.atMillis }

        val turns = turns(athlete, growth, week, workouts, ::dayOf)
        val rest = (days.first()..days.last()).firstOrNull { it !in days }
        val key = turns.firstOrNull()
        val effort = effort(athlete, workouts, turns.mapNotNull { it.moveId }.toSet(), week.last, ::dayOf)
        val away = earlier.values.flatten().maxOrNull()?.let { days.first() - it }

        val panels = buildList {
            val start = "${TrainingWeek.name(TrainingWeek.dayOfWeek(days.first()))}, ${clock(hourOf(first))}."
            val then = when { away == null -> "The first page."; away >= AWAY -> "Back after $away days."; else -> "The week begins." }
            val said = when { away == null -> "The first training of the story."; away >= AWAY -> "The first training after $away days away."; else -> "The first training of the week." }
            add(ChapterPanel(ChapterPanel.Kind.OPENING, "$start $then", "$start $said", days.first(), hourOf(first), 1))
            val middle = buildList {
                effort?.let { add(it to ChapterPanel(ChapterPanel.Kind.EFFORT, it.line, it.said, dayOf(it.at), hourOf(it.at), if (key == null) 3 else 2, it.moveId, it.big)) }
                // Without a day of rest there is room for a second turn.
                turns.take(if (rest == null) 2 else 1).forEach { add(it to ChapterPanel(ChapterPanel.Kind.TURN, it.line, it.said, dayOf(it.at), hourOf(it.at), if (it === key) 3 else 2, it.moveId, it.big)) }
            }.map { it.second to it.first.at }
            val quiet = rest?.let {
                val name = TrainingWeek.name(TrainingWeek.dayOfWeek(it))
                ChapterPanel(ChapterPanel.Kind.REST, "$name. Rest is part of it.", "$name was a day of rest.", it, 18, 1) to it * DAY_MS - offsetMillis(it * DAY_MS)
            }
            (middle + listOfNotNull(quiet)).sortedBy { it.second }.forEach { add(it.first) }
            val n = if (days.size == 1) "One training day" else "${days.size} training days"
            add(
                if (running) ChapterPanel(ChapterPanel.Kind.CLOSING, "To be continued.", "$n so far. This week is still running, so the page can still change.", days.last(), 21, 1)
                else ChapterPanel(ChapterPanel.Kind.CLOSING, "$n. The next page is blank.", "$n in this chapter. The next one is still to be written.", week.last, 21, 1),
            )
        }.let { list -> if (list.any { it.importance == 3 }) list else list.mapIndexed { i, p -> if (i == 0) p.copy(importance = 3) else p } }

        val title = when {
            away == null -> "Day one"
            key?.rank == 0 -> key.line.substringBefore(". ")
            away >= AWAY -> "The return"
            days.size >= 3 && days.size > earlier.values.maxOf { it.size } -> "The fullest week yet"
            days.size >= goal(athlete, weekStartDay) -> "A full week"
            key?.rank == 1 -> if (turns.count { it.rank == 1 } > 1) "Old marks fall" else "Past the old mark"
            key?.rank == 2 -> "Through the gate"
            key?.rank == 3 -> "Face to face"
            days.size == 1 -> "One quiet day"
            else -> if (days.size == 2) "Two days, one line" else "Step by step"
        }
        return WeekChapter(earlier.size + 1, title, weekStartDay, panels, running)
    }

    /** What changed something, the most telling first: 0 a skill, 1 a best, 2 a gate, 3 a duel won, 4 quests, 5 another duel. */
    private fun turns(a: Athlete, g: GrowthState, week: LongRange, workouts: List<WorkoutRecord>, dayOf: (Long) -> Long): List<Turn> = buildList {
        val skills = a.unlockedSkills.filter { it.atMillis > 0 && dayOf(it.atMillis) in week }
            .mapNotNull { u -> SkillCatalog.skills.firstOrNull { it.id == u.skillId }?.let { it to u } }
            .sortedWith(compareByDescending<Pair<com.esf.calisthenics.core.model.Skill, com.esf.calisthenics.core.model.SkillUnlock>> { it.first.rarity.ordinal }.thenBy { it.second.atMillis })
        skills.forEach { (s, u) ->
            val n = amount(u.value, s.unit)
            add(Turn(0, u.atMillis, line("${s.name}. Unlocked with $n.", "${s.name}. Unlocked.", "A new skill. Unlocked."), "Skill unlocked: ${s.name}, $n.", pose(s.id), n))
        }

        val marks = marks(a).filter { dayOf(it.at) <= week.last }.groupBy { it.key }
        marks.values.mapNotNull { all ->
            val before = all.filter { dayOf(it.at) < week.first }.maxOfOrNull { it.value } ?: return@mapNotNull null
            val top = all.filter { dayOf(it.at) in week }.sortedBy { it.at }.maxByOrNull { it.value } ?: return@mapNotNull null
            if (top.value <= before || skills.any { (s, u) -> s.id == top.moveId || u.atMillis == top.at }) null else before to top
        }.sortedWith(compareByDescending<Pair<Int, Mark>> { (b, t) -> t.value.toDouble() / b }.thenBy { it.second.key }).forEach { (before, m) ->
            val n = amount(m.value, m.unit)
            add(Turn(1, m.at, line("${m.name}: from $before to $n.", "$before before. Now $n."), "New best, ${m.name}${load(m)}: from ${amount(before, m.unit)} to $n.", m.moveId, n))
        }

        workouts.filter { Gates.cleared(it) }.maxByOrNull { it.tier.ordinal }?.let { w ->
            val min = maxOf(1, w.elapsedSeconds / 60)
            val boss = Gates.boss(w.gateId!!)
            add(Turn(2, w.atMillis, "Gate cleared in $min min.", "Gate cleared${boss?.let { " against ${it.title}" }.orEmpty()}, in $min min.", w.items.mapNotNull { pose(it.exerciseId) }.lastOrNull(), "$min min"))
        }
        a.duels.filter { it.atMillis > 0 && dayOf(it.atMillis) in week }.sortedWith(compareByDescending<com.esf.calisthenics.core.model.DuelRecord> { it.outcome.score }.thenBy { it.atMillis }).firstOrNull()?.let { d ->
            val you = d.yourResult.toInt(); val them = d.rivalResult.toInt()
            val won = d.outcome == DuelOutcome.WIN
            add(Turn(if (won) 3 else 5, d.atMillis, if (won) "Duel won, $you to $them." else "A duel. $you to $them.", "Duel with ${d.rivalName}, a rival of the app: $you to $them, ${d.test.title.lowercase()}.", pose(d.test), amount(you, d.test.unit)))
        }
        val quests = g.story.clearedDays.filter { it in week }
        if (quests.isNotEmpty()) {
            val n = if (quests.size == 1) "once" else "${quests.size} times"
            add(Turn(4, quests.last() * DAY_MS + DAY_MS / 2, "Daily quest cleared $n.", "The daily quest, cleared $n this week.", null, if (quests.size > 1) "× ${quests.size}" else null))
        }
    }.sortedBy { it.rank }

    /** The set that came closest to their best so far, or the longest session when the sets weren't kept. */
    private fun effort(a: Athlete, workouts: List<WorkoutRecord>, told: Set<String>, lastDay: Long, dayOf: (Long) -> Long): Turn? {
        val best = marks(a).filter { dayOf(it.at) <= lastDay }.groupBy { it.key }.mapValues { (_, l) -> l.maxOf { it.value } }
        val set = marks(a).filter { dayOf(it.at) in lastDay - 6..lastDay }.filter { it.moveId !in told || it.moveId == null }
            .sortedWith(compareByDescending<Mark> { it.moveId != null }.thenByDescending { it.value.toDouble() / best.getValue(it.key) }.thenByDescending { it.loadKg }.thenBy { it.key }.thenBy { it.at }).firstOrNull()
        if (set != null) {
            val n = amount(set.value, set.unit)
            val go = if (set.unit == MeasureUnit.SECONDS) "held" else "one go"
            return if (set.oneGo) Turn(9, set.at, line("${set.name}. $n, $go.", "${set.name}. $n.", "$n, $go."), "The hardest set: ${set.name}${load(set)}, $n, $go.", set.moveId, n)
            else Turn(9, set.at, line("${set.name}. $n.", "$n."), "The hardest effort: ${set.name}, $n.", set.moveId, n)
        }
        val w = workouts.maxByOrNull { it.elapsedSeconds } ?: return null
        val pose = w.items.firstNotNullOfOrNull { pose(it.exerciseId) }
        val min = w.elapsedSeconds / 60
        return if (min > 0) Turn(9, w.atMillis, "$min minutes of work.", "The longest session: $min minutes.", pose, "$min min")
        else Turn(9, w.atMillis, line("${w.circuitName}. Done.", "One workout. Done."), "Workout done: ${w.circuitName}.", pose, null)
    }

    private fun marks(w: WorkoutRecord): List<Mark> = w.items.filter { it.bestRound > 0 }.map {
        val key = if (it.loadKg > 0) "${it.exerciseId}@${it.loadKg}" else WorldRecords.forExercise(it.exerciseId) ?: it.exerciseId
        Mark(key, it.name, it.unit, it.bestRound, it.loadKg, w.atMillis, pose(it.exerciseId), true)
    }

    private fun marks(a: Athlete): List<Mark> = a.workouts.filter { !it.suspicious && it.atMillis > 0 }.flatMap(::marks) + a.performances.filter { it.atMillis > 0 && it.value >= 1 }.mapNotNull { p ->
        val r = WorldRecords.find(p.recordId)
        val s = SkillCatalog.skills.firstOrNull { it.id == p.skillId }
        when {
            r != null -> Mark(r.id, r.title, r.unit, p.value.toInt(), 0.0, p.atMillis, POSE_OF[r.id] ?: pose(r.id), false)
            s != null -> Mark(s.id, s.name, s.unit, p.value.toInt(), 0.0, p.atMillis, pose(s.id), true)
            else -> null
        }
    }

    private fun moments(a: Athlete): List<Long> = (a.workouts.filter { !it.suspicious }.map { it.atMillis } + a.unlockedSkills.map { it.atMillis } + a.duels.map { it.atMillis } + a.performances.map { it.atMillis }).filter { it > 0 }

    private fun day(at: Long, offsetMillis: (Long) -> Int) = (at + offsetMillis(at)).floorDiv(DAY_MS)
    private fun monday(day: Long) = day - TrainingWeek.dayOfWeek(day)
    /** The training days they had chosen when the week began. */
    private fun goal(a: Athlete, monday: Long) = a.plans.lastOrNull { it.sinceDay <= monday }?.days?.size?.takeIf { it > 0 } ?: TrainingWeek.FULL_DAYS
    private fun load(m: Mark) = if (m.loadKg > 0) " with ${if (m.loadKg % 1 == 0.0) "${m.loadKg.toInt()}" else "${m.loadKg}"} kg" else ""
    private fun amount(n: Int, unit: MeasureUnit) = if (unit == MeasureUnit.SECONDS) "$n s" else if (n == 1) "1 rep" else "$n reps"
    private fun clock(h: Int) = when { h == 0 -> "midnight"; h < 12 -> "$h am"; h == 12 -> "noon"; else -> "${h - 12} pm" }

    /** The first text short enough for a caption. Names of the athlete's own exercises can be long. */
    private fun line(vararg options: String): String = options.firstOrNull { it.split(' ').size <= MAX_WORDS && it.length <= 46 } ?: options.last()

    private fun pose(id: String): String? = id.takeIf { SkillPictograms.forSkill(it) != null }
    private fun pose(t: AssessmentTest): String? = pose(when (t) {
        AssessmentTest.PULL_UPS -> "pullup"; AssessmentTest.DIPS -> "bar_dip"; AssessmentTest.PUSH_UPS -> "pushup"; AssessmentTest.PISTOL_SQUATS -> "pistol_squat"
        AssessmentTest.L_SIT -> "lsit_20"; AssessmentTest.HOLLOW_HOLD -> "hollow_hold"; AssessmentTest.BURPEES_3MIN -> "burpee"
    })
    private val POSE_OF = mapOf("pullups_consecutive" to "pullup", "dips_consecutive" to "bar_dip", "muscleups_consecutive" to "bar_muscle_up", "lsit" to "lsit_20", "oap_consecutive" to "one_arm_pullup", "planche_press" to "full_planche", "pushups_1min" to "pushup", "pullups_1min" to "pullup", "burpees_1min" to "burpee")
}
