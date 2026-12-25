package com.esf.calisthenics.core.domain.story

import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.growth.Pauses
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.GrowthState

/** How someone trains, from the least to the most settled. */
enum class TrainingDrive(val title: String, val line: String) {
    READING("Still reading you", "Train on three days and your training personality appears."),
    MOTIVATION("Motivation", "You train in waves. When the spark is there, you use it."),
    CONSISTENCY("Consistency", "You come back week after week, spark or no spark."),
    OBSESSION("Obsession", "Training is part of who you are, and you rest like it matters too."),
}

/**
 * [days] = the last 28 days, oldest first, true when trained. [facts] are the numbers behind the answer, [next] is what
 * would change it. [before] is the reading of a week ago, when it was a different one.
 */
data class Personality(val drive: TrainingDrive, val days: List<Boolean>, val facts: List<String>, val next: String, val before: TrainingDrive?)

/**
 * Reads the last four weeks of training. Only training counts: opening the app is shown, but never lifts the result.
 * More is not always better: seven workout days in a row without rest block Obsession, so nobody has to
 * overtrain for a title. Days paused for an injury or an illness are left out, so older days take their place. Rushed sessions and sessions with under 30% done don't count.
 */
object Personalities {
    const val WINDOW = 28
    const val MAX_WORKOUT_RUN = 6
    /** A session opened and left after a set or two is not a training day. */
    const val MIN_DONE = 0.3
    private const val OPEN_HISTORY = 60

    private class Reading(val drive: TrainingDrive, val days: List<Boolean>, val weeks: List<Int>, val run: Int)

    fun of(a: Athlete, g: GrowthState, today: Long): Personality {
        val now = read(a, g, today)
        val before = read(a, g, today - 7).drive
        val trained = now.days.count { it }
        val opened = g.openDays.count { it in today - WINDOW + 1..today }
        val facts = buildList {
            add("$trained training day${if (trained == 1) "" else "s"} in the last four weeks")
            add("Week by week: ${now.weeks.joinToString(", ")}")
            if (now.run > 1) add("Longest run of workouts without a light or rest day: ${now.run} days")
            if (a.pauses.any { (it.untilDay ?: today) > today - WINDOW }) add("Days paused for an injury or an illness are left out.")
            if (opened > 0) add("App opened on $opened day${if (opened == 1) "" else "s"}. Only training counts here.")
        }
        val next = when (now.drive) {
            TrainingDrive.READING -> TrainingDrive.READING.line
            TrainingDrive.MOTIVATION -> "Two training days a week, three weeks out of four, makes it Consistency."
            TrainingDrive.CONSISTENCY ->
                if (now.run > MAX_WORKOUT_RUN && now.weeks.all { it >= 4 }) "Take a rest day. You train enough for Obsession, but not without rest."
                else "Four training days every week, with at least one rest day, makes it Obsession."
            TrainingDrive.OBSESSION -> "Keep one rest day in every week. That is part of it."
        }
        return Personality(now.drive, now.days, facts, next, before.takeIf { it != now.drive && it != TrainingDrive.READING })
    }

    /** Call when the app opens. */
    fun opened(g: GrowthState, today: Long): GrowthState =
        if (today in g.openDays) g else g.copy(openDays = (g.openDays + today).takeLast(OPEN_HISTORY))

    private fun read(a: Athlete, g: GrowthState, today: Long): Reading {
        val window = generateSequence(today) { it - 1 }.filterNot { Pauses.covers(a, it) }.take(WINDOW).toList().reversed()
        val workouts = a.workouts.filter { !it.suspicious && it.effective >= MIN_DONE }.map { it.atMillis / DAY_MS }.toSet()
        // The daily quest is a light day: it counts as training, but not as a day without rest.
        val days = window.map { it in workouts || it in g.story.clearedDays }
        val weeks = days.chunked(7).map { w -> w.count { it } }
        var run = 0
        var longest = 0
        window.forEach { d -> run = if (d !in workouts) 0 else if (d - 1 in workouts) run + 1 else 1; longest = maxOf(longest, run) }
        val drive = when {
            days.count { it } < 3 -> TrainingDrive.READING
            weeks.all { it >= 4 } && longest <= MAX_WORKOUT_RUN -> TrainingDrive.OBSESSION
            weeks.count { it >= 2 } >= 3 -> TrainingDrive.CONSISTENCY
            else -> TrainingDrive.MOTIVATION
        }
        return Reading(drive, days, weeks, longest)
    }
}
