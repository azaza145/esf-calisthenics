package com.esf.calisthenics.core.domain.growth

import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.domain.training.JointCare
import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.HoldDay
import com.esf.calisthenics.core.model.HoldRun
import com.esf.calisthenics.core.model.HoldTry
import com.esf.calisthenics.core.model.SoreArea
import com.esf.calisthenics.core.model.YearHold

/**
 * Ten Seconds: one hold, ten seconds a day, until 365 days are done.
 *
 *  - The seconds of a day add up, in as many tries as the athlete likes.
 *  - Only days that were done are counted. A break takes nothing away and there is no last date.
 *  - Another hold starts its own year; the old one keeps its days and goes on when it is chosen again.
 *  - The athlete times it alone, so a finished day gives a small fixed XP, once a day, and never Elo.
 */
object YearHolds {
    const val YEAR = 365
    /** Tenths of a second that finish a day. */
    const val GOAL = 100
    const val XP = 10
    /** A clock nobody stopped ends here: ten minutes. */
    const val LONGEST = 6_000

    enum class Step(val title: String) { FIRST("Good to start with"), STRONG("When those feel steady"), HARD("Hard ones") }

    /** [slow]: the weight hangs on straight arms, which asks a lot of the tendons. */
    class Choice(id: String, val step: Step, val easier: String, val slow: Boolean = false) {
        val exercise: Exercise = requireNotNull(ExerciseCatalog.find(id)) { "Unknown exercise $id" }
        val id: String get() = exercise.id
    }

    val choices: List<Choice> = listOf(
        Choice("plank", Step.FIRST, "Knees on the floor"),
        Choice("hollow_hold", Step.FIRST, "Knees bent, or legs higher"),
        Choice("wall_sit", Step.FIRST, "Sit a little higher"),
        Choice("dead_hang", Step.FIRST, "Keep your toes on something"),
        Choice("tuck_l_sit", Step.FIRST, "Keep one foot on the floor"),
        Choice("frog_stand", Step.STRONG, "Keep your toes on the floor"),
        Choice("wall_handstand", Step.STRONG, "Feet lower on the wall"),
        Choice("l_sit", Step.STRONG, "One leg out, or both knees in"),
        Choice("planche_lean", Step.STRONG, "Lean less", slow = true),
        Choice("tuck_front_lever", Step.STRONG, "Hips lower, knees closer", slow = true),
        Choice("handstand", Step.HARD, "Use a wall"),
        Choice("tuck_planche", Step.HARD, "Planche lean, feet on the floor", slow = true),
        Choice("front_lever", Step.HARD, "Knees in, or one leg out", slow = true),
        Choice("full_planche", Step.HARD, "Tuck your knees, or keep your feet down", slow = true),
    )

    const val SLOW = "Tendons adapt more slowly than muscles, so give this one time. Stop at any sharp pain."

    fun choice(id: String): Choice? = choices.firstOrNull { it.id == id }
    fun name(id: String): String = ExerciseCatalog.find(id)?.name ?: id

    /** The sore joints that this hold would load. */
    fun loads(c: Choice, sore: Set<SoreArea>): Set<SoreArea> = JointCare(sore).loaded(c.exercise)
    fun offered(sore: Set<SoreArea>): List<Choice> = choices.filter { loads(it, sore).isEmpty() }

    /** How to do it today: gentler words when a joint is sore. */
    fun cue(c: Choice, sore: Set<SoreArea>): String = if (loads(c, sore).isEmpty()) JointCare(sore).swap(c.exercise).cue else c.exercise.cue

    fun run(y: YearHold, id: String = y.current): HoldRun = y.runs.firstOrNull { it.exercise == id } ?: HoldRun(id)

    /** Starts the year of this hold, or goes on with it. A try that waits belongs to the hold it was done with, so it is settled first. */
    fun choose(y: YearHold?, id: String): YearHold = when {
        choice(id) == null || y?.waiting != null -> y ?: YearHold(choices.first().id)
        y == null -> YearHold(id, listOf(HoldRun(id)))
        else -> y.copy(current = id, runs = if (y.runs.any { it.exercise == id }) y.runs else y.runs + HoldRun(id))
    }

    fun total(d: HoldDay): Int = d.tries.sum()
    fun isDone(d: HoldDay): Boolean = total(d) >= GOAL
    fun done(r: HoldRun): Int = r.days.count(::isDone)
    /** Tenths held on [day]. */
    fun held(r: HoldRun, day: Long): Int = r.days.firstOrNull { it.day == day }?.let(::total) ?: 0
    fun allTenths(r: HoldRun): Int = r.days.sumOf(::total)
    fun best(r: HoldRun): Int = r.days.maxOfOrNull { d -> d.tries.maxOrNull() ?: 0 } ?: 0

    /** The day they are on: the one done today, or the next one to do. */
    fun number(r: HoldRun, today: Long): Int = done(r) + if (held(r, today) >= GOAL) 0 else 1

    /** The best try so far after each day with a try, oldest first: a line that only goes up. */
    fun bests(r: HoldRun): List<Int> {
        var top = 0
        return r.days.map { d -> top = maxOf(top, d.tries.maxOrNull() ?: 0); top }
    }

    // One try: begin, then see every few seconds, stop, correct, and save or drop.
    fun begin(y: YearHold, today: Long): YearHold = if (y.waiting != null) y else y.copy(waiting = HoldTry(today))
    fun seen(y: YearHold, tenths: Int): YearHold = y.copy(waiting = y.waiting?.copy(tenths = tenths.coerceIn(0, LONGEST)))
    fun stop(y: YearHold, tenths: Int): YearHold = y.copy(waiting = y.waiting?.copy(tenths = tenths.coerceIn(0, LONGEST), stopped = true))
    fun correct(y: YearHold, by: Int): YearHold = seen(y, (y.waiting?.tenths ?: 0) + by)
    fun drop(y: YearHold): YearHold = y.copy(waiting = null)

    /** [finished]: this try completed its day. [mark]: the milestone it reached. */
    class Saved(val state: YearHold, val xp: Int, val finished: Boolean, val mark: Mark?)

    /** Writes the waiting try down, on the day it was done. */
    fun save(y: YearHold): Saved {
        val t = y.waiting
        if (t == null || t.tenths <= 0) return Saved(drop(y), 0, false, null)
        val old = run(y)
        val day = old.days.firstOrNull { it.day == t.day } ?: HoldDay(t.day)
        val new = day.copy(tries = day.tries + t.tenths)
        val r = old.copy(days = (old.days.filter { it.day != t.day } + new).sortedBy { it.day })
        val finished = isDone(new) && !isDone(day)
        val pays = finished && (y.lastXpDay == null || t.day > y.lastXpDay!!)
        return Saved(
            y.copy(runs = if (y.runs.any { it.exercise == r.exercise }) y.runs.map { if (it.exercise == r.exercise) r else it } else y.runs + r, waiting = null, lastXpDay = if (pays) t.day else y.lastXpDay),
            if (pays) XP else 0, finished, if (finished) marks(r).lastOrNull { it.day == done(r) } else null,
        )
    }

    /** A milestone and what the athlete's own numbers said on that [epochDay]. */
    class Mark(val day: Int, val epochDay: Long, val line: String)

    val MARKS = listOf(1, 7, 30, 100, 200, YEAR)

    /** The milestones reached, oldest first. */
    fun marks(r: HoldRun): List<Mark> {
        val done = r.days.filter(::isDone)
        return MARKS.filter { it <= done.size }.map { n ->
            val on = done[n - 1].day
            val then = HoldRun(r.exercise, r.days.filter { it.day <= on })
            val first = then.days.first().tries.max()
            val best = best(then)
            val all = "${whole(allTenths(then))} seconds"
            val grew = if (best > first) "Your longest try went from ${words(first)} s on your first day to ${words(best)} s." else "Your longest try is ${words(best)} s."
            Mark(n, on, when (n) {
                1 -> "The first light is on. $all held, ${words(best)} s of them in one go."
                7 -> "Seven days done. $grew"
                30 -> "Thirty days done, $all in all. $grew"
                100 -> "A hundred lights. $grew"
                200 -> "More than half the way up. $all held so far."
                else -> "$all, one day at a time. $grew"
            })
        }
    }

    fun next(r: HoldRun): Int? = MARKS.firstOrNull { it > done(r) }

    /** 43 is "4.3", 100 is "10". */
    fun words(tenths: Int): String = if (tenths % 10 == 0) whole(tenths) else "${whole(tenths)}.${tenths % 10}"

    /** Whole seconds, never rounded up: 36504 is "3,650". */
    fun whole(tenths: Int): String = (tenths / 10).toString().reversed().chunked(3).joinToString(",").reversed()
}
