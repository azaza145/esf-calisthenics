package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.story.Personalities
import com.esf.calisthenics.core.domain.story.TrainingDrive
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.StoryState
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.WorkoutRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V16PersonalityTest {
    private val today = 1000L

    /** One workout on each of these days ago. */
    private fun athlete(daysAgo: Iterable<Int>, done: Double = 1.0, rushed: Boolean = false) = Athlete(
        "a", "Test",
        workouts = daysAgo.map { WorkoutRecord("w$it", "Any", Tier.BEGINNER, CircuitMode.STRENGTH, done, 1, 1000, 1000, (today - it) * DAY_MS, suspicious = rushed) },
    )

    private fun drive(a: Athlete, g: GrowthState = GrowthState()) = Personalities.of(a, g, today).drive

    /** Trains on the first [n] days of every seven. */
    private fun weekly(n: Int, weeks: Int = 4) = (0 until weeks * 7).filter { it % 7 < n }

    @Test fun a_new_athlete_is_not_judged() {
        assertEquals(TrainingDrive.READING, drive(athlete(listOf(0, 1))))
        assertEquals(TrainingDrive.MOTIVATION, drive(athlete(listOf(0, 1, 2))))
    }

    @Test fun steady_weeks_are_consistency_and_bursts_are_motivation() {
        assertEquals(TrainingDrive.CONSISTENCY, drive(athlete(weekly(2))))
        assertEquals(TrainingDrive.CONSISTENCY, drive(athlete(weekly(3, weeks = 3))))
        assertEquals(TrainingDrive.MOTIVATION, drive(athlete(0..5)))
    }

    @Test fun obsession_needs_four_days_every_week_and_rest() {
        assertEquals(TrainingDrive.OBSESSION, drive(athlete(weekly(4))))
        assertEquals(TrainingDrive.OBSESSION, drive(athlete(weekly(6))))
        val noRest = Personalities.of(athlete(0..27), GrowthState(), today)
        assertEquals(TrainingDrive.CONSISTENCY, noRest.drive)
        assertTrue(noRest.next.startsWith("Take a rest day"))
    }

    @Test fun daily_quests_count_as_light_days() {
        val g = GrowthState(story = StoryState(clearedDays = (0..27).map { today - it }))
        assertEquals(TrainingDrive.OBSESSION, drive(athlete(emptyList()), g))
    }

    @Test fun opening_the_app_rushing_or_giving_up_early_never_counts() {
        var g = GrowthState()
        (27 downTo 0).forEach { g = Personalities.opened(g, today - it) }
        assertEquals(28, g.openDays.size)
        assertEquals(g, Personalities.opened(g, today))
        assertEquals(TrainingDrive.READING, drive(athlete(emptyList()), g))
        assertEquals(TrainingDrive.READING, drive(athlete(weekly(4), rushed = true)))
        assertEquals(TrainingDrive.READING, drive(athlete(weekly(4), done = 0.1)))
    }

    @Test fun a_change_since_last_week_is_shown() {
        val p = Personalities.of(athlete(weekly(2, weeks = 3)), GrowthState(), today)
        assertEquals(TrainingDrive.CONSISTENCY, p.drive)
        assertEquals(TrainingDrive.MOTIVATION, p.before)
        assertNull(Personalities.of(athlete(weekly(2, weeks = 6)), GrowthState(), today).before)
    }
}
