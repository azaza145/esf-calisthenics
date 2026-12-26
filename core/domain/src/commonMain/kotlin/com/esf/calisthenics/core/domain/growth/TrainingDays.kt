package com.esf.calisthenics.core.domain.growth

import com.esf.calisthenics.core.domain.training.TrainingWeek
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.MovedDay
import com.esf.calisthenics.core.model.TrainingPlan

/**
 * The days an athlete wants to train on, so that a rest day is a plan and not a miss.
 *
 *  - Until they choose, every day can be a training day, and a day without one is a missed day, as before.
 *  - Rest days never break the training streak or the quest streak, and never add to one either: a streak counts workouts.
 *  - A choice counts from the day it is made, so it can't repair a streak that is already lost.
 *  - A training day can be done on a rest day instead, up to [MAX_LATE] days later. That keeps the streak, and gives
 *    back the freeze it may have cost.
 *  - Training on a rest day counts as the last missed training day by itself.
 */
object TrainingDays {
    const val MAX_LATE = 6
    private const val HISTORY = 40

    /** The days chosen now, 0 for Monday to 6 for Sunday. Empty: any day. */
    fun days(a: Athlete): Set<Int> = a.plans.lastOrNull()?.days.orEmpty()

    private fun daysOn(a: Athlete, day: Long): Set<Int> = a.plans.lastOrNull { it.sinceDay <= day }?.days.orEmpty()

    /** Days that fill a week: the ones they chose, or [TrainingWeek.FULL_DAYS]. */
    fun perWeek(a: Athlete): Int = days(a).size.takeIf { it > 0 } ?: TrainingWeek.FULL_DAYS

    /** Whether [day] is a training day. Always, for an athlete who had not chosen their days yet. */
    fun planned(a: Athlete, day: Long): Boolean {
        val days = daysOn(a, day)
        return when {
            days.isEmpty() || a.movedDays.any { it.to == day } -> true
            a.movedDays.any { it.from == day } -> false
            else -> TrainingWeek.dayOfWeek(day) in days
        }
    }

    /** A day for a light daily quest: the rest days they chose, or Sunday for those who chose none. */
    fun lightDay(a: Athlete, day: Long): Boolean =
        if (days(a).size in 1..6) !planned(a, day) else TrainingWeek.dayOfWeek(day) == 6

    /** Days strictly between [last] and [today] on which they wanted to train and could have. */
    fun missedDays(a: Athlete, last: Long, today: Long): List<Long> = Pauses.missedDays(a, last, today).filter { planned(a, it) }

    fun choose(a: Athlete, days: Set<Int>, today: Long): Athlete {
        val before = a.plans.filter { it.sinceDay < today }
        // Back to the choice that was already there: nothing new to remember.
        if (days == before.lastOrNull()?.days.orEmpty()) return a.copy(plans = before)
        return a.copy(plans = (before + TrainingPlan(days, today)).takeLast(HISTORY))
    }

    /** The next training day after [today]. Null without a choice. */
    fun next(a: Athlete, today: Long): Long? = if (days(a).isEmpty()) null else (today + 1..today + 7).firstOrNull { planned(a, it) }

    private fun trained(a: Athlete): Set<Long> = a.workouts.mapTo(mutableSetOf()) { it.atMillis / DAY_MS }

    /** The last training day that was missed and can still be done on another day. Null when they trained after it. */
    fun missed(a: Athlete, today: Long): Long? {
        if (days(a).isEmpty() || Pauses.current(a) != null) return null
        val after = trained(a).maxOrNull() ?: Long.MIN_VALUE
        return (today - 1 downTo today - MAX_LATE).firstOrNull { d ->
            d > after && daysOn(a, d).isNotEmpty() && planned(a, d) && !Pauses.covers(a, d)
        }
    }

    private fun firstDate(a: Athlete, day: Long): Long = a.movedDays.lastOrNull { it.to == day }?.from ?: day

    /** Where the training day [day] can move to: the first rest day from [today] on, at most [MAX_LATE] days late. */
    fun freeDay(a: Athlete, day: Long, today: Long): Long? {
        val trained = trained(a)
        return (maxOf(today, day + 1)..firstDate(a, day) + MAX_LATE).firstOrNull { !planned(a, it) && it !in trained }
    }

    data class Moved(val athlete: Athlete, val growth: GrowthState)

    /** Moves the training day [day] to [freeDay]. A freeze spent on it comes back. */
    fun move(a: Athlete, g: GrowthState, day: Long, today: Long): Moved {
        val to = freeDay(a, day, today) ?: return Moved(a, g)
        val moves = a.movedDays.filter { it.to != day } + MovedDay(firstDate(a, day), to)
        val frozen = day in g.frozenDays
        return Moved(
            a.copy(movedDays = moves.takeLast(HISTORY)),
            if (!frozen) g else g.copy(
                streakFreezes = maxOf(g.streakFreezes, (g.streakFreezes + 1).coerceAtMost(StreakGuard.MAX_FREEZES)),
                frozenDays = g.frozenDays - day,
            ),
        )
    }

    /** What a workout [today] settles: the session they put off today is done after all, or a rest day makes up for a missed one. */
    fun settle(a: Athlete, today: Long): Athlete {
        if (planned(a, today)) return a
        a.movedDays.lastOrNull { it.from == today && it.to > today }?.let { return a.copy(movedDays = a.movedDays - it) }
        val day = missed(a, today) ?: return a
        return if (freeDay(a, day, today) == today) move(a, GrowthState(), day, today).athlete else a
    }
}
