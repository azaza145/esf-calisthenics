package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.story.Achievement
import com.esf.calisthenics.core.domain.story.Achievements
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.PerformanceEntry
import com.esf.calisthenics.core.model.PerformanceSource
import com.esf.calisthenics.core.model.SkillUnlock
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.WorkoutRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V40AchievementsTest {
    private val a = Athlete("me", "Anna")
    private fun workout(i: Int) = WorkoutRecord("w$i", "Strength", Tier.BEGINNER, CircuitMode.STRENGTH, 1.0, 80, 1000, 1000, i * 1000L)
    private fun pullUps(n: Int, at: Long, told: Boolean = false) = PerformanceEntry("pullups_consecutive", value = n.toDouble(), atMillis = at, source = PerformanceSource.WORKOUT, selfReported = told)

    @Test fun aNewAthleteHasNothingToShow() = assertTrue(Achievements.of(a).isEmpty())

    @Test fun onlyTheLastMilestoneAndOnItsOwnDay() {
        val x = Achievements.of(a.copy(workouts = (1..27).map(::workout).shuffled())).single()
        assertEquals("25 workouts" to 25_000L, x.title to x.atMillis)
        assertEquals("First workout", Achievements.of(a.copy(workouts = listOf(workout(3)))).single().title)
    }

    @Test fun onlyTheBestOfEachRecordAndItSaysHowItWasCounted() {
        val x = Achievements.of(a.copy(performances = listOf(pullUps(9, 1), pullUps(14, 2, told = true), pullUps(12, 3)))).single()
        assertEquals(Achievement.Kind.RECORD, x.kind)
        assertEquals("14 reps", x.number)
        assertEquals("Logged by the athlete", x.proof)
    }

    @Test fun skillsStreakAndLevel() {
        val all = Achievements.of(a.copy(unlockedSkills = listOf(SkillUnlock("muscle_up", 1, atMillis = 5), SkillUnlock("gone_since", 1, atMillis = 6)), streakDays = 12, verified = true, verifiedAtMillis = 9))
        assertEquals(listOf("12 days", "Elo ${a.rating}", "1 rep"), all.map { it.number })
        assertEquals("muscle_up", all.last().skillId)
        // Two days are not a streak worth a card.
        assertTrue(Achievements.of(a.copy(streakDays = 2)).isEmpty())
    }

    @Test fun everyIdIsItsOwn() {
        val all = Achievements.of(a.copy(unlockedSkills = listOf(SkillUnlock("front_lever", 5, atMillis = 5), SkillUnlock("lsit_20", 20, atMillis = 6)), performances = listOf(pullUps(9, 1)), workouts = listOf(workout(1))))
        assertEquals(all.size, all.map { it.id }.distinct().size)
    }
}
