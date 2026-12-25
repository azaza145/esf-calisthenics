package com.esf.calisthenics.core.domain.growth

import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.Pause
import com.esf.calisthenics.core.model.PauseReason

/**
 * A pause for an injury or an illness, so that stopping never costs anything.
 *
 *  - Paused days are not missed days: the training streak and the quest streak stand still and go on afterwards.
 *    They never add to a streak either, so a pause can't be used to gain XP.
 *  - It has no time limit and uses no streak freeze. Freezes spent on days it covers are given back.
 *  - It can start up to [MAX_BACK] days ago: someone who is ill doesn't open the app first.
 *  - Finishing a workout ends it.
 *  - The training personality leaves the paused days out instead of counting them as days without training.
 */
object Pauses {
    const val MAX_BACK = 7
    /** After a pause, the first daily quest is an easy one, if it comes within this many days. */
    const val EASY_DAYS = 7
    private const val HISTORY = 40

    fun current(a: Athlete): Pause? = a.pauses.lastOrNull()?.takeIf { it.untilDay == null }

    /** Days strictly between [last] and [today] that were not paused. */
    fun missedDays(a: Athlete, last: Long, today: Long): List<Long> = (last + 1 until today).filterNot { covers(a, it) }

    fun covers(a: Athlete, day: Long): Boolean = a.pauses.any { day >= it.fromDay && day < (it.untilDay ?: Long.MAX_VALUE) }

    /** The gentle return: paused now, or back from a pause with no quest cleared since. */
    fun easyReturn(a: Athlete, lastCleared: Long?, today: Long): Boolean {
        val until = (a.pauses.lastOrNull() ?: return false).untilDay ?: return true
        return today - until in 0 until EASY_DAYS && (lastCleared == null || lastCleared < until)
    }

    data class Started(val athlete: Athlete, val growth: GrowthState)

    fun start(a: Athlete, g: GrowthState, reason: PauseReason, daysAgo: Int, today: Long): Started {
        if (current(a) != null) return Started(a, g)
        // Not over an earlier pause, nor over days they trained.
        val trained = a.workouts.maxOfOrNull { it.atMillis / DAY_MS } ?: Long.MIN_VALUE
        val from = maxOf(
            today - daysAgo.coerceIn(0, MAX_BACK),
            maxOf(trained, g.story.clearedDays.lastOrNull() ?: Long.MIN_VALUE, a.pauses.lastOrNull()?.untilDay ?: Long.MIN_VALUE),
        ).coerceAtMost(today)
        val returned = g.frozenDays.count { it >= from }
        return Started(
            a.copy(pauses = (a.pauses + Pause(reason, from)).takeLast(HISTORY)),
            g.copy(
                streakFreezes = maxOf(g.streakFreezes, (g.streakFreezes + returned).coerceAtMost(StreakGuard.MAX_FREEZES)),
                frozenDays = g.frozenDays.filter { it < from },
            ),
        )
    }

    /** Today counts again. A pause that ends on the day it began leaves no trace. */
    fun end(a: Athlete, today: Long): Athlete {
        val p = current(a) ?: return a
        val rest = a.pauses.dropLast(1)
        return a.copy(pauses = if (today <= p.fromDay) rest else rest + p.copy(untilDay = today))
    }
}
