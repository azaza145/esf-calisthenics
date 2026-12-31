package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.growth.TrainingDays
import com.esf.calisthenics.core.domain.story.Comeback
import com.esf.calisthenics.core.domain.story.Comeback.Kind
import com.esf.calisthenics.core.domain.story.Comebacks
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.DuelOutcome
import com.esf.calisthenics.core.model.DuelRecord
import com.esf.calisthenics.core.model.ExerciseLog
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.MatchResult
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.Pause
import com.esf.calisthenics.core.model.PauseReason
import com.esf.calisthenics.core.model.PerformanceEntry
import com.esf.calisthenics.core.model.PerformanceSource
import com.esf.calisthenics.core.model.SkillUnlock
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.TrainingPlan
import com.esf.calisthenics.core.model.WorkoutRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V50ComebacksTest {
    private val a = Athlete("me", "Anna")
    /** Monday 5 January 2026. */
    private val mon = 20458L
    private fun at(day: Int, hour: Int = 12) = (mon + day) * DAY_MS + hour * 3_600_000L
    private fun workout(day: Int, completion: Double = 1.0, suspicious: Boolean = false, items: List<ExerciseLog> = emptyList(), name: String = "Park day $day") =
        WorkoutRecord("w$day", name, Tier.BEGINNER, CircuitMode.STRENGTH, completion, 80, 1000, 1000, at(day), suspicious = suspicious, items = items)
    private fun pullUps(target: Int, total: Int, kg: Double = 0.0) = listOf(ExerciseLog("pullup", "Pull-up", MeasureUnit.REPS, target, total, 5, kg))
    private fun result(day: Int, n: Int, source: PerformanceSource = PerformanceSource.RECORD_ATTEMPT, id: String = "pullups_consecutive", hour: Int = 12) = PerformanceEntry(id, value = n.toDouble(), atMillis = at(day, hour), source = source)
    private fun duel(day: Int, rival: String, you: Int, them: Int, test: AssessmentTest = AssessmentTest.DIPS) =
        DuelRecord(rival, rival, test, you.toDouble(), them.toDouble(), if (you > them) DuelOutcome.WIN else if (you < them) DuelOutcome.LOSS else DuelOutcome.DRAW, 1000, 1000, at(day))
    private fun of(x: Athlete, g: GrowthState = GrowthState()): List<Comeback> = Comebacks.of(x, g)

    @Test fun nothingWithoutHistoryAndNothingForTrainingAsUsual() {
        assertTrue(of(a).isEmpty())
        assertTrue(of(a.copy(workouts = listOf(0, 2, 4, 7, 11).map { workout(it) })).isEmpty())
    }

    @Test fun trainingAgainAfterFourDaysAway() {
        val x = of(a.copy(workouts = listOf(workout(5), workout(0)))).single()
        assertEquals(Kind.RETURN, x.kind)
        assertEquals("After 4 days away you came back and did Park day 5.", x.line)
        assertEquals("10 Jan 2026", x.date)
    }

    @Test fun chosenRestDaysAreNeverDaysAway() {
        val sundays = a.copy(plans = listOf(TrainingPlan(setOf(6), mon - 30)), workouts = listOf(workout(6), workout(13)))
        assertTrue(of(sundays).isEmpty())
        // The Sunday between was a training day.
        assertEquals("After 13 days away you came back and did Park day 20.", of(sundays.copy(workouts = listOf(workout(6), workout(20)))).single().line)
        assertTrue(TrainingDays.planned(sundays, mon + 13))
    }

    @Test fun aPauseIsToldAsAPauseWhateverItsLength() {
        val p = a.copy(pauses = listOf(Pause(PauseReason.INJURY, mon + 1, mon + 3)), workouts = listOf(workout(0), workout(3)))
        val line = of(p).single().line
        assertEquals("After a pause of 2 days you came back and did Park day 3.", line)
        assertFalse(line.contains("injury", true))
    }

    @Test fun aSuspiciousWorkoutGivesNoMarkAndIsNoDayAway() {
        assertTrue(of(a.copy(workouts = listOf(workout(0), workout(9, suspicious = true), workout(10)))).isEmpty())
        assertTrue(of(a.copy(workouts = listOf(workout(0, items = pullUps(30, 20)), workout(2, suspicious = true, items = pullUps(30, 40))))).isEmpty())
    }

    @Test fun aRivalOrATestThatWentTheOtherWay() {
        val all = of(a.copy(duels = listOf(duel(9, "Nadia", 25, 20), duel(5, "Omar", 21, 19), duel(4, "Leo", 18, 20), duel(1, "Nadia", 15, 22, AssessmentTest.PULL_UPS))))
        assertEquals(
            listOf("You beat Nadia, 25 to 20 in max parallel-bar dips. The time before, it was 15 to 22 in max pull-ups.", "You beat Omar, 21 to 19 in max parallel-bar dips. Against Leo it was 18 to 20."),
            all.map { it.line },
        )
        // Winning again is no comeback, and neither is a draw.
        assertTrue(of(a.copy(duels = listOf(duel(1, "Leo", 20, 10), duel(2, "Leo", 20, 10), duel(3, "Omar", 9, 10), duel(4, "Omar", 9, 9)))).isEmpty())
    }

    @Test fun firstPlaceInAMatchJudgedBySomebodyElse() {
        fun match(day: Int, rank: Int, own: Boolean = false) = MatchResult("m$day", "Rabat Open", 90, rank, 4, "Sara", at(day), own = own)
        assertEquals("1st of 4 at Rabat Open. The match before, it was place 3 of 4.", of(a, GrowthState(matchResults = listOf(match(9, 1), match(1, 3)))).single().line)
        assertTrue(of(a, GrowthState(matchResults = listOf(match(9, 1, own = true), match(1, 3)))).isEmpty())
    }

    @Test fun aTargetReachedAfterAll() {
        val x = of(a.copy(workouts = listOf(workout(4, items = pullUps(30, 32)), workout(2, items = pullUps(30, 24))))).single()
        assertEquals("Pull-up: 32 reps in one workout. The target was 30, and on 7 Jan you had 24.", x.line)
        // An easier target reached is not the one that was missed; another weight is another exercise; nothing done is not a miss.
        assertTrue(of(a.copy(workouts = listOf(workout(2, items = pullUps(30, 24)), workout(4, items = pullUps(25, 26))))).isEmpty())
        assertTrue(of(a.copy(workouts = listOf(workout(2, items = pullUps(30, 24, 10.0)), workout(4, items = pullUps(30, 30))))).isEmpty())
        assertTrue(of(a.copy(workouts = listOf(workout(2, items = pullUps(30, 0)), workout(4, items = pullUps(30, 30))))).isEmpty())
        // Once: the same miss is not counted again.
        assertEquals(1, of(a.copy(workouts = listOf(2 to 24, 4 to 30, 6 to 31).map { (d, n) -> workout(d, items = pullUps(30, n)) })).size)
    }

    @Test fun aWholeCircuitReachedAfterAll() {
        val x = of(a.copy(workouts = listOf(workout(2, 0.8, name = "Strength"), workout(4, 1.0, name = "Strength"), workout(6, 1.0, name = "Strength")))).single()
        assertEquals("Strength: 100% of its target. On 7 Jan it was 80%.", x.line)
    }

    @Test fun anOldBestPassedAfterTwoTries() {
        val x = of(a.copy(performances = listOf(result(1, 12), result(3, 10), result(5, 11), result(8, 14)))).single()
        assertEquals(Kind.BEST to at(8), x.kind to x.atMillis)
        assertTrue(x.line, x.line.contains("14 reps, a new best. You kept trying after your 12, 2 times"))
        // One try is not enough, two on one day are one, and a planned set is not a try.
        assertTrue(of(a.copy(performances = listOf(result(1, 12), result(3, 10), result(8, 14)))).isEmpty())
        assertTrue(of(a.copy(performances = listOf(result(1, 12), result(3, 10), result(3, 11, hour = 13), result(8, 14)))).isEmpty())
        assertTrue(of(a.copy(performances = listOf(result(1, 12), result(3, 5, PerformanceSource.WORKOUT), result(5, 5, PerformanceSource.WORKOUT), result(8, 14)))).isEmpty())
    }

    @Test fun aSkillUnlockedAfterTriesBelowIt() {
        fun with(vararg tries: PerformanceEntry) = a.copy(performances = tries.toList() + PerformanceEntry("lsit", "lsit_20", 22.0, atMillis = at(9), source = PerformanceSource.SKILL), unlockedSkills = listOf(SkillUnlock("lsit_20", 22, atMillis = at(9))))
        assertEquals("L-sit, unlocked with 22 s. It asks for 20 s, and your first try before was 14.", of(with(result(3, 14, id = "lsit"))).single { it.kind == Kind.SKILL }.line)
        assertTrue(of(with()).isEmpty())
        assertTrue(of(with(result(2, 14, id = "lsit"), result(3, 25, id = "lsit"))).none { it.kind == Kind.SKILL })
    }

    @Test fun oneMarkForEachKindAndDayNewestFirstWithItsOwnId() {
        val two = listOf(ExerciseLog("pullup", "Pull-up", MeasureUnit.REPS, 30, 20, 5), ExerciseLog("bar_dip", "Dip", MeasureUnit.REPS, 30, 20, 5))
        val all = of(a.copy(workouts = listOf(workout(0, 0.7, items = two), workout(8, items = two.map { it.copy(total = 30) }), workout(20))))
        assertEquals(listOf(Kind.RETURN to 20, Kind.RETURN to 8, Kind.TARGET to 8), all.map { it.kind to (it.day - mon).toInt() })
        assertEquals(all.size, all.map { it.id }.distinct().size)
    }

    @Test fun theWordsAreKind() {
        val lines = of(a.copy(duels = listOf(duel(1, "Leo", 1, 2), duel(3, "Leo", 3, 2)), workouts = listOf(workout(0, 0.7, items = pullUps(30, 20), name = "Strength"), workout(9, items = pullUps(30, 30), name = "Strength")))).map { it.line }
        assertEquals(3, lines.size)
        (lines + Kind.entries.flatMap { listOf(it.label, it.rule) }).forEach { w -> assertTrue(w, listOf("fail", "lost", "loss", "missed", "fell", "\u2014").none { it in w.lowercase() }) }
    }
}
