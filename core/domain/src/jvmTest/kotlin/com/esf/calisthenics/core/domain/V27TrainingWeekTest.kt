package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.training.TrainingWeek
import com.esf.calisthenics.core.domain.training.recommendedMode
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.AvatarPrefs
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.TrainingGoal
import com.esf.calisthenics.core.model.WorkoutRecord
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

/** The days of the week behind the athlete that fills up, and the workout that Start opens. */
class V27TrainingWeekTest {
    private val day = LocalDate.of(2026, 12, 25).toEpochDay() // a Friday

    private fun workout(d: Long) = WorkoutRecord("w$d", "c", Tier.BEGINNER, CircuitMode.STRENGTH, 1.0, 100, 1000, 1000, d * DAY_MS + 1)

    @Test
    fun `the week starts on Monday`() {
        for (d in day - 10..day + 10) assertEquals(LocalDate.ofEpochDay(d).dayOfWeek.value - 1, TrainingWeek.dayOfWeek(d))
    }

    @Test
    fun `only the workouts of this week are shown`() {
        val a = Athlete("a", "Test", workouts = listOf(workout(day), workout(day - 4), workout(day - 5)))
        assertEquals(listOf(true, false, false, false, true, false, false), TrainingWeek.trained(a, day))
        assertEquals(List(7) { false }, TrainingWeek.trained(Athlete("a", "Test"), day))
    }

    @Test
    fun `today's workout follows the goal`() {
        assertEquals(CircuitMode.STRENGTH, Athlete("a", "Test").recommendedMode())
        TrainingGoal.entries.forEach { g ->
            assertEquals(g.mode, Athlete("a", "Test", prefs = AvatarPrefs(goal = g)).recommendedMode())
        }
    }
}
