package com.esf.calisthenics.core.domain.training

import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.CircuitMode

/** The kind of workout that fits the athlete's goal, or their test result when they chose no goal. */
fun Athlete.recommendedMode(): CircuitMode =
    prefs?.goal?.mode ?: if (assessment?.recommendHybrid == true) CircuitMode.HYBRID else CircuitMode.STRENGTH

/** The seven days of the current week, for the row of days on the first screen. */
object TrainingWeek {
    private const val DAY_MS = 86_400_000L

    /** 0 for Monday to 6 for Sunday. Day 0 of the epoch was a Thursday. */
    fun dayOfWeek(epochDay: Long): Int = ((epochDay + 3) % 7).toInt()

    /** From Monday to Sunday: was there a workout that day? */
    fun trained(a: Athlete, today: Long): List<Boolean> {
        val monday = today - dayOfWeek(today)
        val days = a.workouts.mapTo(mutableSetOf()) { it.atMillis / DAY_MS }
        a.lastWorkoutEpochDay?.let(days::add)
        return List(7) { monday + it in days }
    }

    /** Training days that fill the athlete for a week. The other three are for rest, and more than four fill it no further. */
    const val FULL_DAYS = 4

    /** How full the athlete is this week, 0 to 1. */
    fun fullness(trained: List<Boolean>): Float = (trained.count { it }.toFloat() / FULL_DAYS).coerceAtMost(1f)

    fun fullnessWords(trained: List<Boolean>): String = when (val left = FULL_DAYS - trained.count { it }) {
        FULL_DAYS -> "Every training day fills your athlete."
        1 -> "Train once more and your athlete is full."
        in 2..3 -> "$left more training days and your athlete is full."
        else -> "Your athlete is full this week. Rest counts too."
    }
}
