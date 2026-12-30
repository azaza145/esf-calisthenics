package com.esf.calisthenics.core.domain.story

import com.esf.calisthenics.core.domain.challenge.ReviewFlag
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.growth.Pauses
import com.esf.calisthenics.core.domain.growth.Season
import com.esf.calisthenics.core.domain.growth.TrainingDays
import com.esf.calisthenics.core.domain.records.WorldRecords
import com.esf.calisthenics.core.domain.skills.SkillCatalog
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.DuelOutcome
import com.esf.calisthenics.core.model.DuelRecord
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.PerformanceEntry
import com.esf.calisthenics.core.model.PerformanceSource

/** One time the athlete got back up. [line] tells it with their own numbers. */
data class Comeback(val kind: Kind, val atMillis: Long, val line: String) {
    val day: Long get() = atMillis / DAY_MS
    val id: String get() = "${kind.name}_$day"
    val date: String get() = Comebacks.date(day)

    /** [rule]: when a mark is given, in words anyone can check in the history. */
    enum class Kind(val label: String, val rule: String) {
        RETURN("Came back", "A workout after a pause, or after 4 days or more without one. If you chose your training days, one of them has to be among those days: rest days alone are a plan."),
        REMATCH("Won the next one", "A duel won against a rival, or at a test, that went the other way before. Or 1st place in a judged match after another place."),
        TARGET("Reached the target", "A target reached, in an exercise or a whole circuit, that you had worked for in an earlier workout without reaching it."),
        BEST("Passed an old best", "A new best after 2 or more tries under the old one, on different days. A set in a workout is never one of those tries, because it follows a plan."),
        SKILL("Unlocked it after all", "A skill unlocked after one or more logged tries below what it asks."),
    }
}

/**
 * Counts the times the athlete got back up, never the falls. Worked out from the saved history each time: nothing is stored.
 *
 *  - One mark at most for each kind and day, so the number can't be pushed up in one session.
 *  - Suspicious workouts give no mark, and results that are under review are left out.
 *  - Only histories that are kept whole are read, so a mark never disappears later. That leaves out the daily quests,
 *    where only the last days are kept.
 */
object Comebacks {
    const val AWAY_DAYS = 4
    const val TRIES = 2

    /** Newest first. */
    fun of(a: Athlete, g: GrowthState): List<Comeback> =
        (returns(a) + rematches(a, g) + targets(a) + bests(a) + skills(a)).filter { it.atMillis > 0 }.sortedBy { it.atMillis }
            .distinctBy { it.id }.sortedWith(compareByDescending<Comeback> { it.atMillis }.thenBy { it.kind })

    fun date(day: Long, year: Boolean = true): String {
        val (y, m, d) = Season.civil(day)
        return "$d ${MONTHS[m - 1]}" + if (year) " $y" else ""
    }

    private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    private fun returns(a: Athlete): List<Comeback> {
        // A suspicious workout gives no mark, but its day was not a day away either.
        val days = a.workouts.filter { it.atMillis > 0 }.groupBy { it.atMillis / DAY_MS }
        return days.keys.sorted().zipWithNext().mapNotNull { (last, day) ->
            val w = days.getValue(day).filterNot { it.suspicious }.minByOrNull { it.atMillis } ?: return@mapNotNull null
            val paused = (last + 1 until day).count { Pauses.covers(a, it) }
            val away = (day - last - 1).toInt()
            val after = when {
                paused > 0 -> "a pause of ${if (paused == 1) "1 day" else "$paused days"}"
                away >= AWAY_DAYS && TrainingDays.missedDays(a, last, day).isNotEmpty() -> "$away days away"
                else -> return@mapNotNull null
            }
            Comeback(Comeback.Kind.RETURN, w.atMillis, "After $after you came back and did ${w.circuitName}.")
        }
    }

    private fun rematches(a: Athlete, g: GrowthState): List<Comeback> {
        val out = mutableListOf<Comeback>()
        val rivals = mutableMapOf<String, DuelRecord>()
        val tests = mutableMapOf<AssessmentTest, DuelRecord>()
        a.duels.sortedBy { it.atMillis }.forEach { d ->
            when (d.outcome) {
                DuelOutcome.LOSS -> { rivals[d.rivalId] = d; tests[d.test] = d }
                DuelOutcome.WIN -> {
                    val rival = rivals.remove(d.rivalId)
                    val test = tests.remove(d.test)
                    val now = "${score(d)} in ${d.test.title.lower()}"
                    if (rival != null) out += Comeback(Comeback.Kind.REMATCH, d.atMillis, "You beat ${d.rivalName}, $now. The time before, it was ${score(rival)}${if (rival.test == d.test) "" else " in ${rival.test.title.lower()}"}.")
                    else if (test != null) out += Comeback(Comeback.Kind.REMATCH, d.atMillis, "You beat ${d.rivalName}, $now. Against ${test.rivalName} it was ${score(test)}.")
                }
                DuelOutcome.DRAW -> Unit
            }
        }
        var before: com.esf.calisthenics.core.model.MatchResult? = null
        g.matchResults.filter { it.proves }.sortedBy { it.atMillis }.forEach { m ->
            before?.takeIf { it.rank > 1 && m.rank == 1 }?.let { out += Comeback(Comeback.Kind.REMATCH, m.atMillis, "1st of ${m.of} at ${m.match}. The match before, it was place ${it.rank} of ${it.of}.") }
            before = m
        }
        return out
    }

    private fun score(d: DuelRecord) = "${d.yourResult.toInt()} to ${d.rivalResult.toInt()}"
    private fun String.lower() = if (startsWith("L-")) this else replaceFirstChar { it.lowercase() }

    private class Miss(val target: Int, val done: Int, val day: Long)

    private fun targets(a: Athlete): List<Comeback> {
        val out = mutableListOf<Comeback>()
        val circuits = mutableMapOf<String, Pair<Double, Long>>()
        val open = mutableMapOf<String, List<Miss>>()
        a.workouts.filterNot { it.suspicious }.sortedBy { it.atMillis }.forEach { w ->
            val day = w.atMillis / DAY_MS
            val key = "${w.circuitName}:${w.tier}:${w.mode}:${w.custom}"
            if (w.completion >= 1 - EPS) circuits.remove(key)?.let { (share, on) ->
                out += Comeback(Comeback.Kind.TARGET, w.atMillis, "${w.circuitName}: 100% of its target. On ${date(on, false)} it was ${(share * 100 + EPS).toInt()}%.")
            } else if (w.completion > 0) circuits[key] = w.completion to day

            w.items.groupBy { it.exerciseId to it.loadKg }.forEach { (exercise, logs) ->
                val target = logs.sumOf { it.target }
                val total = logs.sumOf { it.total }
                // Nothing done: left out that day, not missed.
                if (target <= 0 || total <= 0) return@forEach
                val id = "${exercise.first}:${exercise.second}"
                val (reached, still) = open[id].orEmpty().partition { it.target <= total }
                reached.maxByOrNull { it.target }?.let { m ->
                    out += Comeback(Comeback.Kind.TARGET, w.atMillis, "${logs[0].name}: ${amount(total, logs[0].unit)} in one workout. The target was ${m.target}, and on ${date(m.day, false)} you had ${m.done}.")
                }
                open[id] = if (total < target) still + Miss(target, total, day) else still
            }
        }
        return out
    }

    /** What was measured, by metric, without the results under review. */
    private fun results(a: Athlete): Map<String, List<PerformanceEntry>> {
        val doubted = a.verifications.flatMap { v ->
            v.scores.filter { s -> s.flags.any { f -> ReviewFlag.entries.any { it.name == f && it.blocksRanking } } }.mapNotNull { s -> WorldRecords.forTest(s.test)?.let { it to v.takenAtMillis } }
        }.toSet()
        return a.performances.filter { (it.recordId to it.atMillis) !in doubted }.sortedBy { it.atMillis }
            .groupBy { it.recordId ?: "skill:${it.skillId}" }
    }

    private fun bests(a: Athlete): List<Comeback> = results(a).flatMap { (metric, list) ->
        val record = WorldRecords.find(metric)
        val skill = list[0].skillId?.let(SkillCatalog::find)
        val name = record?.title ?: skill?.name ?: return@flatMap emptyList()
        val unit = record?.unit ?: skill?.unit ?: MeasureUnit.REPS
        val out = mutableListOf<Comeback>()
        var best = 0.0
        var under = 0
        // A warm-up before a best is not a try under it: only the best of each day counts.
        list.groupBy { it.atMillis / DAY_MS }.values.forEach { day ->
            val top = day.maxBy { it.value }
            if (top.value > best) {
                if (best > 0 && under >= TRIES) out += Comeback(Comeback.Kind.BEST, top.atMillis, "$name: ${amount(top.value.toInt(), unit)}, a new best. You kept trying after your ${best.toInt()}, $under times, and passed it.")
                best = top.value
                under = 0
            } else if (day.any { it.source != PerformanceSource.WORKOUT } && top.value < best) under++
        }
        out
    }

    private fun skills(a: Athlete): List<Comeback> {
        val results = results(a)
        return a.unlockedSkills.mapNotNull { u ->
            val s = SkillCatalog.find(u.skillId) ?: return@mapNotNull null
            val before = listOfNotNull(WorldRecords.forSkill(s.id), "skill:${s.id}").flatMap { results[it].orEmpty() }.filter { it.atMillis < u.atMillis }
            val tries = before.filter { it.source != PerformanceSource.WORKOUT }
            if (tries.isEmpty() || before.any { it.value >= s.target }) return@mapNotNull null
            val best = tries.maxOf { it.value }.toInt()
            val asks = amount(s.target, s.unit)
            Comeback(Comeback.Kind.SKILL, u.atMillis, "${s.name}, unlocked with ${amount(u.value, s.unit)}. It asks for $asks, and ${if (tries.size == 1) "your first try" else "the best of your ${tries.size} tries"} before was $best.")
        }
    }

    private fun amount(n: Int, unit: MeasureUnit) = if (unit == MeasureUnit.SECONDS) "$n s" else if (n == 1) "1 rep" else "$n reps"

    private const val EPS = 1e-6
}
