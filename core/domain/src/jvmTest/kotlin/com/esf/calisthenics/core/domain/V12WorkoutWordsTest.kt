package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.story.WorkoutMoment
import com.esf.calisthenics.core.domain.story.WorkoutWords
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.ExerciseLog
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.WorkoutRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V12WorkoutWordsTest {
    private fun workout(day: Long, completion: Double = 1.0, best: Int = 10, suspicious: Boolean = false, exercise: String = "pull_up") = WorkoutRecord(
        "w$day", "Intermediate Strength", Tier.INTERMEDIATE, CircuitMode.STRENGTH, completion, 100, 1200, 1200, day * DAY_MS,
        elapsedSeconds = 1500, suspicious = suspicious,
        items = listOf(ExerciseLog(exercise, "Pull-up", MeasureUnit.REPS, 40, (40 * completion).toInt(), best)),
    )

    private fun after(w: WorkoutRecord, vararg log: WorkoutRecord, streak: Int = 1) =
        WorkoutWords.after(Athlete("a", "Test", workouts = log.toList()), w, streak)

    @Test fun a_new_best_names_the_old_and_the_new_number() {
        val m = after(workout(3, best = 12), workout(1, best = 10), workout(2, best = 9))
        assertEquals(WorkoutMoment.NEW_BEST, m.moment)
        assertTrue(m.fact, "10" in m.fact && "12" in m.fact && "Pull-up" in m.fact)
    }

    @Test fun a_first_try_or_a_rushed_best_is_not_a_new_best() {
        assertNotEquals(WorkoutMoment.NEW_BEST, after(workout(2, exercise = "dip"), workout(1)).moment)
        assertEquals(WorkoutMoment.RUSHED, after(workout(2, best = 50, suspicious = true), workout(1)).moment)
        // A rushed session in the past doesn't raise the bar either.
        assertEquals(WorkoutMoment.NEW_BEST, after(workout(3, best = 11), workout(1), workout(2, best = 90, suspicious = true)).moment)
    }

    @Test fun each_result_gets_its_own_kind_of_message() {
        assertEquals(WorkoutMoment.MILESTONE, after(workout(1)).moment)
        assertEquals(WorkoutMoment.COMEBACK, after(workout(9), workout(1)).moment)
        assertEquals(WorkoutMoment.STREAK, after(workout(3), workout(2), workout(1), streak = 3).moment)
        assertEquals(WorkoutMoment.STRONG, after(workout(2), workout(1)).moment)
        assertEquals(WorkoutMoment.SOLID, after(workout(2, 0.8), workout(1)).moment)
        assertEquals(WorkoutMoment.TOUGH, after(workout(2, 0.4), workout(1)).moment)
        val revenge = after(workout(2, 0.9), workout(1, 0.6))
        assertEquals(WorkoutMoment.REVENGE, revenge.moment)
        assertTrue(revenge.fact, "60%" in revenge.fact && "90%" in revenge.fact)
    }

    @Test fun the_same_result_twice_in_a_row_gets_a_different_quote() {
        val first = after(workout(2), workout(1))
        val second = after(workout(3), workout(2), workout(1))
        assertEquals(first.moment, second.moment)
        assertNotEquals(first.quote, second.quote)
    }

    @Test fun every_moment_has_several_distinct_lines() {
        WorkoutMoment.entries.forEach { m ->
            val lines = WorkoutWords.LINES.getValue(m)
            assertTrue("$m", lines.size >= 3 && lines.toSet().size == lines.size)
        }
    }
}
