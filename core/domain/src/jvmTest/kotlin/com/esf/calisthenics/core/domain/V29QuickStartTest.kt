package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.assessment.QuickStart
import com.esf.calisthenics.core.domain.ranks.ExerciseRanks
import com.esf.calisthenics.core.domain.repository.Clock
import com.esf.calisthenics.core.domain.story.DailyQuest
import com.esf.calisthenics.core.domain.training.BlockResult
import com.esf.calisthenics.core.domain.training.BodyFit
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.domain.training.ExerciseProgress
import com.esf.calisthenics.core.domain.training.SessionScoring
import com.esf.calisthenics.core.domain.usecase.CompleteWorkoutUseCase
import com.esf.calisthenics.core.domain.usecase.GenerateCircuitUseCase
import com.esf.calisthenics.core.domain.usecase.SubmitAssessmentUseCase
import com.esf.calisthenics.core.domain.usecase.Verification
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.Equipment
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.QuickAnswers
import com.esf.calisthenics.core.model.QuickAnswers.Plank
import com.esf.calisthenics.core.model.QuickAnswers.PullUps
import com.esf.calisthenics.core.model.QuickAnswers.PushUps
import com.esf.calisthenics.core.model.Tier
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Three questions and a two-minute workout, before the level test. */
class V29QuickStartTest {
    private val all = PushUps.entries.flatMap { p -> PullUps.entries.flatMap { u -> Plank.entries.map { QuickAnswers(p, u, it) } } }

    private fun signUp(a: QuickAnswers) = FakeAthletes().also { r -> runBlocking { SubmitAssessmentUseCase(r, Clock { 1_000 }).quick("Kai", a) } }

    @Test fun a_guess_is_careful_and_says_that_it_is_one() {
        all.forEach { a ->
            val r = QuickStart.estimate(a, 5)
            assertTrue(r.estimated)
            assertTrue("$a", r.tier <= Tier.INTERMEDIATE)
            assertTrue(r.weakDomains.isEmpty())
            assertFalse(r.recommendHybrid)
            assertEquals(0.0, r.scores.first { it.test == AssessmentTest.PISTOL_SQUATS }.raw, 0.0)
        }
        assertEquals(Tier.BEGINNER, QuickStart.estimate(QuickAnswers(PushUps.FEW, PullUps.NONE, Plank.MEDIUM), 5).tier)
        // A stronger answer never gives a lower level.
        PushUps.entries.zipWithNext().forEach { (less, more) ->
            assertTrue(QuickStart.estimate(QuickAnswers(less, PullUps.FEW, Plank.LONG), 5).composite <= QuickStart.estimate(QuickAnswers(more, PullUps.FEW, Plank.LONG), 5).composite)
        }
    }

    @Test fun the_first_workout_takes_two_minutes_anywhere() {
        all.forEach { a ->
            val c = QuickStart.firstWorkout(a)
            assertEquals(2, c.estimatedMinutes)
            assertEquals(120, SessionScoring.estimatedSeconds(c))
            c.blocks.single().items.forEach {
                assertEquals(Equipment.NONE, it.exercise.equipment)
                assertFalse(BodyFit.jumps(it.exercise.id))
                assertEquals(ExerciseCatalog.find(it.exercise.id), it.exercise)
            }
            // About two and a half seconds a repetition, and the rest between the rounds: the time it says is the time it takes.
            val b = c.blocks.single()
            val seconds = b.rounds * b.items.sumOf { if (it.exercise.unit == MeasureUnit.SECONDS) it.target * 10 else it.target * 25 } / 10 + b.restSeconds
            assertTrue("$a: $seconds s", seconds in 60..150)
        }
    }

    @Test fun a_new_athlete_starts_unverified_with_a_workout_that_gives_xp_and_no_elo() = runBlocking {
        val answers = QuickAnswers(PushUps.SOME, PullUps.FEW, Plank.MEDIUM)
        val repo = signUp(answers)
        val a = repo.athlete.value!!
        assertEquals("Kai", a.name)
        assertFalse(a.verified)
        assertTrue(a.isAssessed)
        val c = QuickStart.firstWorkout(answers)
        val b = c.blocks.single()
        val totals = b.items.map { it.target * b.rounds }
        val o = CompleteWorkoutUseCase(repo, Clock { 200_000 })(c, listOf(BlockResult(0, totals, totals, 100)), 100)
        assertFalse("two minutes are not too fast", o.score.suspicious)
        assertTrue(o.xp.total >= 50)
        assertEquals(a.rating, repo.athlete.value!!.rating)
        assertEquals(0, repo.athlete.value!!.ratedGames)
        assertEquals(1, o.streakDays)
    }

    @Test fun a_guess_is_never_shown_as_a_tested_result() {
        val a = signUp(QuickAnswers(PushUps.LOTS, PullUps.MANY, Plank.LONG)).athlete.value!!
        assertTrue(ExerciseRanks.table(a).all { it.rank == 0 })
        assertNull(ExerciseProgress.stats(a, "pushup").testBest)
        assertTrue(Verification.canVerify(a, 5))
    }

    @Test fun every_workout_and_the_quest_work_from_a_guess() {
        all.forEach { answers ->
            val a = signUp(answers).athlete.value!!
            CircuitMode.entries.forEach { m -> assertTrue(GenerateCircuitUseCase()(a, a.tier, m).blocks.all { b -> b.items.isNotEmpty() && b.items.all { it.target > 0 } }) }
            assertTrue(DailyQuest.targets(a, GrowthState(), 20_600).values.all { it > 0 })
        }
    }

    @Test fun the_level_test_replaces_the_guess() = runBlocking {
        val repo = signUp(QuickAnswers(PushUps.SOME, PullUps.FEW, Plank.MEDIUM))
        SubmitAssessmentUseCase(repo, Clock { 9_000 })("Kai", AssessmentTest.entries.associateWith { it.anchors[2] })
        assertFalse(repo.athlete.value!!.assessment!!.estimated)
        assertEquals(2, repo.athlete.value!!.assessment!!.weakDomains.size)
    }
}
