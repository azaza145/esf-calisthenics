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
}
