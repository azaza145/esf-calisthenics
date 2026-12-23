package com.esf.calisthenics.core.domain.story

import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.domain.training.ExerciseProgress
import com.esf.calisthenics.core.domain.training.ProgressPoint
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.MeasureUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/** One possible cause checked against the log. [evidence] always quotes the athlete's own numbers. */
data class Lead(val name: String, val guilty: Boolean, val evidence: String)

sealed interface PersonalCase {
    /** Not enough sessions on any exercise yet. */
    data class NeedsMoreData(val sessionsLeft: Int) : PersonalCase
    /** Enough data, and every exercise is still moving. */
    data class AllClear(val exercises: Int) : PersonalCase
    data class Open(
        val exercise: String,
        val unit: MeasureUnit,
        val best: Int,
        /** Sessions in a row without a new best. */
        val stuckSessions: Int,
        val leads: List<Lead>,
        /** Null when the log clears every suspect: the cause is outside the app. */
        val what: String?,
        val why: String,
        val fix: String,
    ) : PersonalCase
}

/**
 * The detective reads the athlete's own workout log, finds the exercise that stopped improving, and checks
 * four causes the log can really show. It names the most likely one and says so when it finds none.
 *
 *  - Stuck = the last [STUCK] sessions or more brought no new best round.
 *  - Causes, checked in this order over the last [WINDOW] sessions: long breaks (8+ days apart on average),
 *    too little rest (under 1.5 days between days that train the same movement family), targets too hard
 *    (under 80% done), and a routine that never changes (same volume within 5%, 95%+ done).
 */
object PersonalCases {
    const val MIN_SESSIONS = 4
    const val STUCK = 3
    const val WINDOW = 6

    fun investigate(a: Athlete): PersonalCase {
        val clean = a.copy(workouts = a.workouts.filterNot { it.suspicious }.sortedByDescending { it.atMillis })
        val trained = ExerciseProgress.trained(clean).map { s -> s.exerciseId to s.points.filter { it.bestRound > 0 } }.filter { it.second.isNotEmpty() }
        val ready = trained.filter { it.second.size >= MIN_SESSIONS }
        if (ready.isEmpty()) return PersonalCase.NeedsMoreData(MIN_SESSIONS - (trained.maxOfOrNull { it.second.size } ?: 0))
        val (id, points) = ready.filter { stuckFor(it.second) >= STUCK }.maxByOrNull { stuckFor(it.second) }
            ?: return PersonalCase.AllClear(ready.size)
        return open(clean, id, points)
    }

    /** Sessions since the one that set the current best. */
    internal fun stuckFor(points: List<ProgressPoint>): Int = points.lastIndex - points.indexOfFirst { p -> p.bestRound == points.maxOf { it.bestRound } }

    private fun open(a: Athlete, id: String, all: List<ProgressPoint>): PersonalCase.Open {
        val recent = all.takeLast(WINDOW)
        val log = a.workouts.flatMap { it.items }.first { it.exerciseId == id }
        val sessionGap = averageGap(recent.map { it.atMillis / DAY_MS })

        val domain = ExerciseCatalog.find(id, a)?.domain
        val from = recent.first().atMillis
        val familyDays = a.workouts.filter { w -> w.atMillis >= from && w.items.any { x -> x.total > 0 && (x.exerciseId == id || (domain != null && ExerciseCatalog.find(x.exerciseId, a)?.domain == domain)) } }
            .map { it.atMillis / DAY_MS }
        val restGap = averageGap(familyDays)
        val family = domain?.displayName?.lowercase() ?: "these"

        val planned = recent.filter { it.target > 0 }
        val done = if (planned.isEmpty()) 1.0 else planned.map { it.total.toDouble() / it.target }.average()
        val mean = if (planned.isEmpty()) 0.0 else planned.map { it.target }.average()
        val flat = planned.size >= MIN_SESSIONS && planned.all { abs(it.target - mean) <= mean * 0.05 }

        val breaks = sessionGap >= 8.0
        val noRest = !breaks && restGap < 1.5
        val tooHard = !breaks && !noRest && done < 0.8
        val routine = !breaks && !noRest && !tooHard && flat && done >= 0.95

        val leads = listOf(
            Lead("Long breaks", breaks, "You train it every ${days(sessionGap)} on average."),
            Lead("Too little rest", noRest, "Your $family sessions are ${days(restGap)} apart on average."),
            Lead("Targets too hard", tooHard, "You finish ${(done * 100).roundToInt()}% of the planned ${log.unit.short} on average."),
            Lead("The same routine", routine, if (flat) "Your last ${planned.size} sessions all asked for about ${mean.roundToInt()} ${log.unit.short}." else "Your targets changed between sessions."),
        )
        val (what, why, fix) = when {
            breaks -> Triple("The breaks are too long.", "Strength fades slowly without practice, so each session wins back what the last break cost instead of adding to it.", "Train it at least once every 4 or 5 days, even if the session is short.")
            noRest -> Triple("Your muscles don't get time to recover.", "You get stronger during rest. When hard sessions for the same muscles come almost every day, tiredness hides your progress.", "Leave about two days between $family sessions, and train something else in between.")
            tooHard -> Triple("The targets are above your level right now.", "Stopping far short every time gives you tiring sets, but few good ones to build on.", "Lower the target by about 20%, finish every set cleanly, then add a little each week.")
            routine -> Triple("Your body is used to this workout.", "You complete it every time, so nothing asks your body for more.", "Add one or two ${log.unit.short} per round, slow the lowering, or choose a harder variation.")
            else -> Triple(null, "Your breaks, rest, targets and routine all look fine. The cause is probably outside this log.", "Check your sleep, food and technique. Filming one set from the side is a good start.")
        }
        return PersonalCase.Open(log.name, log.unit, all.maxOf { it.bestRound }, stuckFor(all), leads, what, why, fix)
    }

    /** Mean days between distinct training days. */
    private fun averageGap(epochDays: List<Long>): Double {
        val d = epochDays.distinct().sorted()
        return if (d.size < 2) 0.0 else (d.last() - d.first()).toDouble() / (d.size - 1)
    }

    private fun days(x: Double): String {
        val r = (x * 10).roundToInt() / 10.0
        val n = if (r == r.toInt().toDouble()) r.toInt().toString() else r.toString()
        return if (r == 1.0) "$n day" else "$n days"
    }
}
