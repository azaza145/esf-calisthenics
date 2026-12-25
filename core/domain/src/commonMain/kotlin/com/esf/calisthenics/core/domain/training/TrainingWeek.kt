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

    /** From Monday to Sunday: was there a workout that day? A freeze moves [Athlete.lastWorkoutEpochDay] to a day without one. */
    fun trained(a: Athlete, today: Long): List<Boolean> {
        val monday = today - dayOfWeek(today)
        val days = a.workouts.mapTo(mutableSetOf()) { it.atMillis / DAY_MS }
        return List(7) { monday + it in days }
    }

    /** Training days that fill the athlete for a week, until they choose their own days. The other three are for rest, and more fill it no further. */
    const val FULL_DAYS = 4

    /** How full the athlete is this week, 0 to 1. [goal] is the number of days they want to train (see TrainingDays). */
    fun fullness(trained: List<Boolean>, goal: Int = FULL_DAYS): Float = (trained.count { it }.toFloat() / goal).coerceAtMost(1f)

    fun fullnessWords(trained: List<Boolean>, goal: Int = FULL_DAYS): String {
        val done = trained.count { it }
        return when (val left = goal - done) {
            1 -> if (done == 0) "One training day fills your athlete." else "Train once more and your athlete is full."
            in 2..7 -> if (done == 0) "Every training day fills your athlete." else "$left more training days and your athlete is full."
            else -> "Your athlete is full this week. Rest counts too."
        }
    }

    private val NAMES = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

    /** [dayOfWeek] in words. */
    fun name(dayOfWeek: Int): String = NAMES[dayOfWeek]

    /** The epoch day [day], as said on the day [today]: "tomorrow", "Friday". For days less than a week away. */
    fun say(day: Long, today: Long): String = when (day - today) { -1L -> "yesterday"; 0L -> "today"; 1L -> "tomorrow"; else -> name(dayOfWeek(day)) }
}
