package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.growth.ArcPhase
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.growth.Pauses
import com.esf.calisthenics.core.domain.growth.TrainingArcs
import com.esf.calisthenics.core.domain.training.JointCare
import com.esf.calisthenics.core.model.ArcKind
import com.esf.calisthenics.core.model.AssessmentResult
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.ExerciseLog
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.Pause
import com.esf.calisthenics.core.model.PauseReason
import com.esf.calisthenics.core.model.PerformanceEntry
import com.esf.calisthenics.core.model.PerformanceSource
import com.esf.calisthenics.core.model.SoreArea
import com.esf.calisthenics.core.model.TestScore
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.TrainingArc
import com.esf.calisthenics.core.model.TrainingPlan
import com.esf.calisthenics.core.model.WorkoutRecord
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V55TrainingArcTest {
    private val t0 = 20_000L
    private fun workout(d: Long, vararg items: ExerciseLog) = WorkoutRecord("w$d", "c", Tier.BEGINNER, CircuitMode.STRENGTH, 1.0, 80, 1000, 1000, d * DAY_MS + 5, items = items.toList())
    private fun pullUps(n: Int) = ExerciseLog("pullup", "Pull-up", MeasureUnit.REPS, n, n, n)
    private fun tested(pull: Double, estimated: Boolean = false) =
        AssessmentResult(listOf(TestScore(AssessmentTest.PULL_UPS, pull, 0.0)), 0.0, 0.0, 0.0, Tier.BEGINNER, Tier.BEGINNER, emptyList(), emptyMap(), 600, (t0 - 30) * DAY_MS, estimated)
    private val a = Athlete("me", "Anna", tier = Tier.INTERMEDIATE, assessment = tested(10.0))
    private fun goal(x: Athlete = a) = TrainingArcs.goals(x, t0 * DAY_MS).first { it.ref == "PULL_UPS" }
    private fun arc(weeks: Int = 6) = TrainingArcs.begin(goal(), null, 12, weeks, 3, " for me ", t0)

    @Test fun goalsComeOnlyFromTheirOwnResults() {
        assertTrue(TrainingArcs.goals(Athlete("n", "New"), 0).all { it.kind == ArcKind.SKILL && it.best == 0 })
        // The three quick questions are a guess, not a result.
        assertTrue(TrainingArcs.goals(a.copy(assessment = tested(10.0, estimated = true)), 0).none { it.kind == ArcKind.TEST })
        assertEquals(13, goal(a.copy(workouts = listOf(workout(t0 - 3, pullUps(13))))).best)
        val b = a.copy(performances = listOf("plank" to 90.0, "pullups_1h" to 200.0, "pullups_consecutive" to 11.0).map { (id, v) -> PerformanceEntry(id, value = v, atMillis = 0, source = PerformanceSource.RECORD_ATTEMPT) })
        // An hour of pull-ups is no goal for a few weeks, and the same thing is never offered twice.
        assertEquals(listOf("plank"), TrainingArcs.goals(b, 0).filter { it.kind == ArcKind.RECORD }.map { it.ref })
        assertEquals(11, goal(b).best)
    }

    @Test fun everyGoalHasATrainingForEveryWeek() {
        val all = a.copy(
            tier = Tier.LEGEND, rating = 3000, assessment = tested(10.0).copy(scores = AssessmentTest.entries.map { TestScore(it, 10.0, 0.0) }),
            performances = com.esf.calisthenics.core.domain.records.WorldRecords.all.map { PerformanceEntry(it.id, value = 8.0, atMillis = 0, source = PerformanceSource.EVENT) },
        )
        for (x in listOf(all, all.copy(sore = mapOf(SoreArea.SHOULDER to t0, SoreArea.WRIST to t0)))) TrainingArcs.goals(x, t0 * DAY_MS).forEach { g ->
            val made = TrainingArcs.begin(g, g.steps.firstOrNull(), TrainingArcs.suggest(g.best, g.unit, 6), 6, 3, "", t0)
            assertTrue(TrainingArcs.title(made).isNotBlank())
            assertEquals(g.unit, TrainingArcs.unit(made))
            val c = assertNotNullOf(TrainingArcs.training(x, TrainingArcs.view(x, made, t0), t0 * DAY_MS)).circuit
            assertTrue(c.custom)
            c.blocks.flatMap { it.items }.forEach { assertTrue("${g.ref}: ${it.exercise.id}", JointCare.of(x).easy(it.exercise)) }
        }
    }
    private fun <T : Any> assertNotNullOf(x: T?): T { assertNotNull(x); return x!! }

    @Test fun theSuggestionIsModestAndAlwaysMore() {
        assertEquals(11, TrainingArcs.suggest(10, MeasureUnit.REPS, 4))
        assertEquals(48, TrainingArcs.suggest(40, MeasureUnit.REPS, 8))
        assertEquals(2, TrainingArcs.suggest(1, MeasureUnit.REPS, 8))
        assertEquals(12, TrainingArcs.suggest(10, MeasureUnit.SECONDS, 4))
    }

    @Test fun weeksBuildThenGetLighterAndCountRealTrainings() {
        val x = a.copy(workouts = listOf(t0 + 8, t0 + 7, t0 + 2, t0 + 2, t0, t0 - 1).map { workout(it) })
        val v = TrainingArcs.view(x, arc(), t0 + 8)
        assertEquals(listOf(ArcPhase.START) + List(4) { ArcPhase.BUILD } + ArcPhase.LIGHTER, v.weeks.map { it.phase })
        assertEquals(listOf(2, 2, 0), v.weeks.take(3).map { it.done })
        assertEquals(listOf(3, 2), listOf(v.weeks[0].planned, v.weeks.last().planned))
        assertEquals(1, v.current)
        assertEquals("Week 2 of 6 · 34 days to go", TrainingArcs.line(GrowthState(arc = arc()), x, t0 + 8))
        assertEquals(t0 + 42, v.day)
        fun sets(day: Long) = TrainingArcs.training(x, TrainingArcs.view(x, arc(), day), day * DAY_MS)!!.circuit.blocks.sumOf { it.rounds * it.items.size }
        assertTrue(sets(t0 + 36) < sets(t0) && sets(t0) < sets(t0 + 8))
        // Their own training days decide, from the week after they chose them.
        val days = a.copy(plans = listOf(TrainingPlan(setOf(0, 2, 4, 5), t0 + 3)))
        assertEquals(listOf(3, 4, 4, 4, 4, 3), TrainingArcs.view(days, arc(), t0).weeks.map { it.planned })
    }

    @Test fun aPauseMovesTheDayByItsLength() {
        val now = a.copy(pauses = listOf(Pause(PauseReason.ILLNESS, t0 + 10)))
        val v = TrainingArcs.view(now, arc(), t0 + 15)
        assertEquals(t0 + 47, v.day)
        assertTrue(v.paused)
        assertNull(TrainingArcs.training(now, v, (t0 + 15) * DAY_MS))
        val back = Pauses.end(now, t0 + 20)
        val after = TrainingArcs.view(back, arc(), t0 + 25)
        assertEquals(t0 + 52, after.day)
        assertEquals(6, after.weeks.size)
        assertEquals(2, after.current)
        // Moved by hand after the pause: the pause is not added again. Moved during it: the days that follow are.
        assertEquals(t0 + 60, TrainingArcs.day(back, TrainingArcs.move(arc(), t0 + 60, t0 + 25), t0 + 30))
        assertEquals(t0 + 63, TrainingArcs.day(now, TrainingArcs.move(arc(), t0 + 60, t0 + 15), t0 + 18))
        // Ill after the day has gone by: it stays where it was.
        assertEquals(t0 + 42, TrainingArcs.day(a.copy(pauses = listOf(Pause(PauseReason.ILLNESS, t0 + 42))), arc(), t0 + 50))
    }

    @Test fun theDayStaysOpen() {
        val g = GrowthState(arc = arc())
        assertEquals("Today is the day", TrainingArcs.line(g, a, t0 + 42))
        assertEquals("Your day is open, whenever you are ready", TrainingArcs.line(g, a, t0 + 300))
        assertNull(TrainingArcs.line(GrowthState(), a, t0))
        val v = TrainingArcs.view(a, arc(), t0 + 300)
        assertTrue(v.dayIsHere && v.current == v.weeks.size && v.along == 1f && v.week == null)
        listOf(0L, 1, 3, 10, 80).forEach { d ->
            val moved = TrainingArcs.view(a, TrainingArcs.move(arc(), t0 + 20 + d, t0 + 20), t0 + 20)
            assertEquals(ArcPhase.LIGHTER, moved.weeks.last().phase)
            assertEquals(t0 + 20 + d, moved.day)
        }
    }

    @Test fun theResultIsReadFromTheDayOn() {
        val before = a.copy(workouts = listOf(workout(t0 + 30, pullUps(13))))
        assertNull(TrainingArcs.read(before, arc(), t0 + 42))
        val on = before.copy(workouts = listOf(workout(t0 + 43, pullUps(12))) + before.workouts)
        assertEquals(12, TrainingArcs.read(on, arc(), t0 + 43))
    }

    @Test fun closingIsKindAndTheSameXpWhateverTheResult() {
        val x = a.copy(workouts = listOf(workout(t0 + 9), workout(t0 + 2)))
        val all = listOf(12, 11, 10, 6, 0, null).map { TrainingArcs.close(x, arc(), it, t0 + 42) }
        assertTrue(all.all { it.xp == TrainingArcs.XP && it.arc.trainings == 2 && it.arc.closedOn == t0 + 42 })
        assertEquals(5, all.map { TrainingArcs.words(it.arc) }.distinct().size)
        all.forEach { c -> listOf("fail", "miss", "late", "only 6", "should").forEach { assertFalse(it in TrainingArcs.words(c.arc).lowercase()) } }
        // No quick XP by moving the day to today, nor for an arc without any training.
        assertEquals(0, TrainingArcs.close(x, TrainingArcs.move(arc(), t0 + 10, t0 + 10), 12, t0 + 10).xp)
        assertEquals(0, TrainingArcs.close(a, arc(), 12, t0 + 42).xp)
        assertEquals(all[0].arc, TrainingArcs.remember(emptyList(), all[0].arc).single())
    }

    @Test fun oldFilesStillOpen() {
        val g = Json.decodeFromString(GrowthState.serializer(), "{}")
        assertNull(g.arc)
        val saved = GrowthState(arc = arc(), pastArcs = listOf(TrainingArcs.close(a, arc(), 12, t0 + 42).arc))
        assertEquals(saved, Json.decodeFromString(GrowthState.serializer(), Json.encodeToString(GrowthState.serializer(), saved)))
        assertEquals("for me", (saved.arc as TrainingArc).why)
    }
}
