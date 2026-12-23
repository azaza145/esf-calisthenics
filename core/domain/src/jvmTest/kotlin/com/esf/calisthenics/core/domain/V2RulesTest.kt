package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.events.BattleEvents
import com.esf.calisthenics.core.domain.events.EventWeek
import com.esf.calisthenics.core.domain.repository.Clock
import com.esf.calisthenics.core.domain.rivals.RivalSimulator
import com.esf.calisthenics.core.domain.training.AutoRegulation
import com.esf.calisthenics.core.domain.training.BlockResult
import com.esf.calisthenics.core.domain.training.CircuitGenerator
import com.esf.calisthenics.core.domain.training.SessionAdvice
import com.esf.calisthenics.core.domain.training.SessionEvaluator
import com.esf.calisthenics.core.domain.training.SessionScoring
import com.esf.calisthenics.core.domain.usecase.ChallengeRivalUseCase
import com.esf.calisthenics.core.domain.usecase.CompleteWorkoutUseCase
import com.esf.calisthenics.core.domain.usecase.EnterEventUseCase
import com.esf.calisthenics.core.domain.usecase.GenerateCircuitUseCase
import com.esf.calisthenics.core.domain.usecase.ObserveLeaderboardUseCase
import com.esf.calisthenics.core.domain.usecase.PlayEventMatchUseCase
import com.esf.calisthenics.core.domain.usecase.SubmitAssessmentUseCase
import com.esf.calisthenics.core.domain.usecase.VerifyLevelUseCase
import com.esf.calisthenics.core.domain.usecase.VerifyOutcome
import com.esf.calisthenics.core.domain.usecase.Verification
import com.esf.calisthenics.core.domain.usecase.WeeklyEventsUseCase
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.EventKind
import com.esf.calisthenics.core.model.EventParticipant
import com.esf.calisthenics.core.model.EventStatus
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.WorkoutRecord
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.random.Random

class V2RulesTest {
    private val day = 86_400_000L
    private var now = 20_000 * day // 2024-10-04
    private val clock = Clock { now }

    private val intermediate = mapOf(
        AssessmentTest.PULL_UPS to 12.0, AssessmentTest.DIPS to 18.0, AssessmentTest.PUSH_UPS to 35.0,
        AssessmentTest.PISTOL_SQUATS to 5.0, AssessmentTest.L_SIT to 15.0, AssessmentTest.HOLLOW_HOLD to 45.0,
        AssessmentTest.BURPEES_3MIN to 50.0,
    )

    private fun hybrid() = CircuitGenerator.generate(Tier.INTERMEDIATE, CircuitMode.HYBRID, null)

    private fun blocks(c: Circuit, ratio: Double, secondsFraction: Double?) = c.blocks.mapIndexed { i, b ->
        BlockResult(
            i, b.items.map { it.target * b.rounds }, b.items.map { (it.target * b.rounds * ratio).toInt() },
            secondsFraction?.let { (SessionScoring.estimatedSeconds(b) * it).toInt() },
        )
    }

    // --- time factor -------------------------------------------------------------------------

    @Test fun `time factor is estimate over actual clamped to 0_8 to 1_2`() {
        assertEquals(1.0, SessionScoring.timeFactor(600, 600), 1e-9)
        assertEquals(1.2, SessionScoring.timeFactor(600, 300), 1e-9)
        assertEquals(0.8, SessionScoring.timeFactor(600, 1200), 1e-9)
        assertEquals(600.0 / 550, SessionScoring.timeFactor(600, 550), 1e-9)
    }

    @Test fun `estimated seconds per format`() {
        val c = hybrid() // EMOM 8 rounds + AMRAP
        assertEquals(8 * 60, SessionScoring.estimatedSeconds(c.blocks[0]))
        assertEquals(12 * 60, SessionScoring.estimatedSeconds(c.blocks[1]))
        assertEquals(c.estimatedMinutes * 60, SessionScoring.estimatedSeconds(c))
    }

    @Test fun `slow timed blocks lower effective completion, fast ones raise it`() {
        val c = hybrid()
        val slow = SessionScoring.score(c, blocks(c, 1.0, 1.5), 2000)
        assertEquals(1.0, slow.completion, 1e-9)
        assertEquals(0.8, slow.timeFactor, 1e-9)
        assertEquals(0.8, slow.effectiveCompletion, 1e-9)
        val fast = SessionScoring.score(c, blocks(c, 1.0, 0.9), 1100)
        assertEquals(1.0 / 0.9, fast.timeFactor, 1e-3)
        assertFalse(fast.suspicious)
    }

    @Test fun `sets blocks ignore time`() {
        val c = CircuitGenerator.generate(Tier.INTERMEDIATE, CircuitMode.STRENGTH, null)
        val s = SessionScoring.score(c, blocks(c, 1.0, 0.1), SessionScoring.estimatedSeconds(c))
        assertEquals(1.0, s.timeFactor, 1e-9)
    }

    @Test fun `under half the estimate at 100 percent is suspicious`() {
        val c = hybrid()
        val est = SessionScoring.estimatedSeconds(c)
        assertTrue(SessionScoring.score(c, blocks(c, 1.0, null), est / 2 - 1).suspicious)
        assertFalse(SessionScoring.score(c, blocks(c, 1.0, null), est / 2 + 1).suspicious)
        assertFalse("not claiming 100%", SessionScoring.score(c, blocks(c, 0.8, null), 10).suspicious)
    }

    @Test fun `suspicious session halves XP and leaves Elo and overload alone`() = runTest {
        val athletes = FakeAthletes()
        athletes.save(Athlete("1", "A", tier = Tier.INTERMEDIATE, rating = 1200, verified = true))
        val c = hybrid()
        val out = CompleteWorkoutUseCase(athletes, clock)(c, blocks(c, 1.0, null), 60)
        assertTrue(out.score.suspicious)
        assertEquals(1200, out.ratingAfter)
        val full = out.xp.copy(suspiciousPenalty = 0).total
        assertEquals((full + 1) / 2, -out.xp.suspiciousPenalty)
        val a = athletes.current()!!
        assertEquals(0, a.ratedGames)
        assertNull(a.sessionsByCircuit["INTERMEDIATE:HYBRID"]?.takeIf { it > 0 })
        assertTrue(a.workouts.first().suspicious)
    }

    // --- auto-regulation ---------------------------------------------------------------------

    @Test fun `auto regulation multiplier is clamped effective completion`() {
        assertEquals(0.85, AutoRegulation.multiplier(0.5), 1e-9)
        assertEquals(0.93, AutoRegulation.multiplier(0.93), 1e-9)
        assertEquals(1.15, AutoRegulation.multiplier(1.4), 1e-9)
    }

    @Test fun `next circuit targets follow what was really done`() = runTest {
        val athletes = FakeAthletes()
        athletes.save(Athlete("1", "A", tier = Tier.INTERMEDIATE, rating = 1200, verified = true))
        val gen = GenerateCircuitUseCase()
        val first = gen(athletes.current()!!, Tier.INTERMEDIATE, CircuitMode.ENDURANCE)
        // 80% done, on time: multiplier 0.85 (clamped), overload not advanced.
        CompleteWorkoutUseCase(athletes, clock)(first, blocks(first, 0.8, 1.0), SessionScoring.estimatedSeconds(first))
        assertEquals(0.85, athletes.current()!!.circuitMultipliers["INTERMEDIATE:ENDURANCE"]!!, 1e-9)
        val second = gen(athletes.current()!!, Tier.INTERMEDIATE, CircuitMode.ENDURANCE)
        first.blocks[0].items.zip(second.blocks[0].items).forEach { (a, b) ->
            assertTrue("${a.target} -> ${b.target}", b.target <= a.target)
        }
        assertTrue(first.blocks[0].items.sumOf { it.target } > second.blocks[0].items.sumOf { it.target })
    }

    // --- session evaluation ------------------------------------------------------------------

    private fun record(eff: Double) = WorkoutRecord("x", "c", Tier.INTERMEDIATE, CircuitMode.HYBRID, eff, 0, 0, 0, 0, effectiveCompletion = eff)

    @Test fun `rolling average of last 5 drives advice`() {
        assertNull(SessionEvaluator.advice(List(4) { record(1.5) }))
        assertEquals(SessionAdvice.READY_TO_REVERIFY, SessionEvaluator.advice(List(5) { record(1.35) }))
        assertEquals(SessionAdvice.TRAIN_TIER_DOWN, SessionEvaluator.advice(List(5) { record(0.6) }))
        assertNull(SessionEvaluator.advice(List(5) { record(1.0) }))
        // Only the 5 most recent count (newest first).
        assertNull(SessionEvaluator.advice(List(5) { record(1.0) } + List(5) { record(0.2) }))
    }

    // --- verification ------------------------------------------------------------------------

    @Test fun `self report is provisional and gated until verified`() = runTest {
        val athletes = FakeAthletes()
        val rivals = FakeRivals(RivalSimulator.seed(10, Random(1)))
        SubmitAssessmentUseCase(athletes, clock)("Anwar", intermediate)
        val a = athletes.current()!!
        assertEquals(Tier.INTERMEDIATE, a.tier)
        assertFalse(a.verified)
        assertEquals(1000, a.rating)
        assertEquals(0L, a.totalXp)

        assertFalse(ObserveLeaderboardUseCase(athletes, rivals)().first().any { it.isYou })
        assertEquals(listOf(Tier.BEGINNER, Tier.INTERMEDIATE), GenerateCircuitUseCase().selectableTiers(a))
        try { ChallengeRivalUseCase(athletes, rivals, clock)("rival_0", AssessmentTest.PULL_UPS, 5.0); fail() } catch (_: IllegalStateException) {}
        try { EnterEventUseCase(athletes, clock)(EventKind.PULL_UP_CLASH); fail() } catch (_: IllegalStateException) {}
    }

    @Test fun `live verification sets tier and Elo from live results, XP stays 0`() = runTest {
        val athletes = FakeAthletes()
        SubmitAssessmentUseCase(athletes, clock)("Anwar", intermediate)
        // Live: weaker than claimed.
        val live = intermediate.mapValues { it.value * 0.4 }
        val out = VerifyLevelUseCase(athletes, clock)(live) as VerifyOutcome.Verified
        val a = athletes.current()!!
        assertTrue(a.verified)
        assertEquals(Tier.BEGINNER, a.tier)
        assertEquals(out.result.initialRating, a.rating)
        assertEquals((600 + 12 * out.result.composite).let { Math.round(it).toInt() }, a.rating)
        assertEquals(0L, a.totalXp)
        assertEquals(now, a.verifiedAtMillis)
        assertTrue(GenerateCircuitUseCase().selectableTiers(a).contains(Tier.INTERMEDIATE))
    }

    @Test fun `re-verification waits 28 days and keeps the earned rating`() = runTest {
        val athletes = FakeAthletes()
        SubmitAssessmentUseCase(athletes, clock)("Anwar", intermediate)
        val verify = VerifyLevelUseCase(athletes, clock)
        verify(intermediate)
        athletes.save(athletes.current()!!.copy(rating = 1333))
        now += 27 * day
        assertTrue(verify(intermediate) is VerifyOutcome.TooSoon)
        now += day
        val again = verify(intermediate.mapValues { it.value * 2 }) as VerifyOutcome.Verified
        assertTrue(again.result.tier > Tier.INTERMEDIATE)
        assertEquals(1333, athletes.current()!!.rating)
    }

    @Test fun `confirm target is the raw result at the bottom of the tier`() {
        assertEquals(0, Verification.confirmTarget(AssessmentTest.PULL_UPS, Tier.BEGINNER))
        // Intermediate starts at composite 35: pull-up anchors 5 (25) .. 12 (50) -> 5 + 0.4 Ã— 7 = 7.8 -> 8
        assertEquals(8, Verification.confirmTarget(AssessmentTest.PULL_UPS, Tier.INTERMEDIATE))
    }

    // --- battle events -----------------------------------------------------------------------

    @Test fun `three events a week rotating deterministically`() {
        val w = EventWeek(2026, 51)
        assertEquals(BattleEvents.kindsFor(w), BattleEvents.kindsFor(EventWeek(2026, 51)))
        assertEquals(3, BattleEvents.kindsFor(w).distinct().size)
        assertTrue(BattleEvents.kindsFor(w) != BattleEvents.kindsFor(EventWeek(2026, 52)))
        assertEquals(EventWeek(2026, 51), BattleEvents.weekOf(1_797_400_000_000L)) // 2026-12-16
    }

    @Test fun `bracket seeds 1v8 4v5 2v7 3v6 by Elo`() {
        val rivals = RivalSimulator.eventRivals(Tier.ADVANCED, 7, Random(3))
        val ms = BattleEvents.seed(EventParticipant("you", "Me", 1500, 0, isYou = true), rivals)
        assertEquals(listOf(1 to 8, 4 to 5, 2 to 7, 3 to 6), ms.map { it.a.seed to it.b.seed })
        val bySeed = ms.flatMap { listOf(it.a, it.b) }.sortedBy { it.seed }
        assertEquals(bySeed.map { it.rating }, bySeed.map { it.rating }.sortedDescending())
        rivals.forEach { assertEquals(Tier.ADVANCED, RivalSimulator.tierForRating(it.rating)) }
    }

    @Test fun `hybrid gauntlet scores are the sum of test scores`() {
        val s = BattleEvents.score(EventKind.HYBRID_GAUNTLET, mapOf(AssessmentTest.PUSH_UPS to 35.0, AssessmentTest.BURPEES_3MIN to 50.0))
        assertEquals(100.0, s, 1e-9)
        assertEquals(12.0, BattleEvents.score(EventKind.PULL_UP_CLASH, mapOf(AssessmentTest.PULL_UPS to 12.0)), 1e-9)
    }

    @Test fun `winning every round makes you champion with XP, Elo and badge`() = runTest {
        val athletes = FakeAthletes()
        athletes.save(Athlete("1", "Anwar", tier = Tier.INTERMEDIATE, rating = 1200, verified = true))
        val kind = WeeklyEventsUseCase(clock)(athletes.current()!!).first().kind
        val key = EnterEventUseCase(athletes, clock)(kind)
        val play = PlayEventMatchUseCase(athletes, Random(9))
        val monster = kind.tests.associateWith { 999.0 }
        repeat(3) { play(key, monster) }
        val a = athletes.current()!!
        val run = a.events.single()
        assertEquals(EventStatus.CHAMPION, run.status)
        assertEquals(3 * 100 + 500, run.xpEarned)
        assertEquals(800L, a.totalXp)
        assertTrue(a.rating > 1200)
        assertEquals(3, a.ratedGames)
        assertEquals(BattleEvents.championBadge(run), a.badges.single())
        assertEquals(7, run.matches.size)
    }

    @Test fun `losing the quarter-final eliminates you and the bracket is finished by simulation`() = runTest {
        val athletes = FakeAthletes()
        athletes.save(Athlete("1", "Anwar", tier = Tier.INTERMEDIATE, rating = 1200, verified = true))
        val kind = WeeklyEventsUseCase(clock)(athletes.current()!!).first().kind
        val key = EnterEventUseCase(athletes, clock)(kind)
        val out = PlayEventMatchUseCase(athletes, Random(9))(key, kind.tests.associateWith { 0.0 })
        assertFalse(out.result.won)
        val run = athletes.current()!!.events.single()
        assertEquals(EventStatus.ELIMINATED, run.status)
        assertEquals(0, run.xpEarned)
        assertTrue(out.ratingAfter < out.ratingBefore)
        assertEquals(7, run.matches.size)
        assertTrue(run.matches.all { it.played })
        assertNull(BattleEvents.yourOpenMatch(run))
    }
}
