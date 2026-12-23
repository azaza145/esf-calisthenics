package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.repository.AthleteRepository
import com.esf.calisthenics.core.domain.repository.Clock
import com.esf.calisthenics.core.domain.repository.RivalRepository
import com.esf.calisthenics.core.domain.rivals.RivalSimulator
import com.esf.calisthenics.core.domain.usecase.ChallengeRivalUseCase
import com.esf.calisthenics.core.domain.usecase.CompleteWorkoutUseCase
import com.esf.calisthenics.core.domain.usecase.GenerateCircuitUseCase
import com.esf.calisthenics.core.domain.usecase.SubmitAssessmentUseCase
import com.esf.calisthenics.core.domain.usecase.VerifyLevelUseCase
import com.esf.calisthenics.core.domain.usecase.VerifyOutcome
import com.esf.calisthenics.core.domain.training.BlockResult
import com.esf.calisthenics.core.domain.training.SessionScoring
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.ItemResult
import com.esf.calisthenics.core.model.Rival
import com.esf.calisthenics.core.model.Tier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class FakeAthletes : AthleteRepository {
    override val athlete = MutableStateFlow<Athlete?>(null)
    override suspend fun current() = athlete.value
    override suspend fun save(athlete: Athlete) { this.athlete.value = athlete }
}

class FakeRivals(initial: List<Rival>) : RivalRepository {
    override val rivals = MutableStateFlow(initial)
    override suspend fun current() = rivals.value
    override suspend fun save(rivals: List<Rival>) { this.rivals.value = rivals }
}

class UseCaseTest {
    private val day = 86_400_000L
    private var now = 100 * day
    private val clock = Clock { now }

    @Test fun `full flow assessment then workouts then duel`() = runTest {
        val athletes = FakeAthletes()
        val results = mapOf(
            AssessmentTest.PULL_UPS to 10.0, AssessmentTest.DIPS to 15.0, AssessmentTest.PUSH_UPS to 35.0,
            AssessmentTest.PISTOL_SQUATS to 4.0, AssessmentTest.L_SIT to 12.0, AssessmentTest.HOLLOW_HOLD to 45.0,
            AssessmentTest.BURPEES_3MIN to 45.0,
        )
        val assessment = SubmitAssessmentUseCase(athletes, clock)("Anwar", results)
        assertEquals(Tier.INTERMEDIATE, assessment.tier)
        // Self-report is provisional: Elo 1000, no XP, not verified.
        assertEquals(1000, athletes.current()!!.rating)
        assertEquals(0L, athletes.current()!!.totalXp)
        assertEquals(false, athletes.current()!!.verified)

        val verified = VerifyLevelUseCase(athletes, clock)(results) as VerifyOutcome.Verified
        val start = athletes.current()!!.rating
        assertEquals(verified.result.initialRating, start)
        assertEquals(0L, athletes.current()!!.totalXp)

        val gen = GenerateCircuitUseCase()
        val complete = CompleteWorkoutUseCase(athletes, clock)
        val circuit = gen(athletes.current()!!, Tier.INTERMEDIATE, CircuitMode.HYBRID)
        fun perfect(c: com.esf.calisthenics.core.model.Circuit) = c.blocks.mapIndexed { i, b ->
            BlockResult(i, b.items.map { it.target * b.rounds }, b.items.map { (it.target * b.rounds * 1.3).toInt() },
                SessionScoring.estimatedSeconds(b))
        }
        val honest = SessionScoring.estimatedSeconds(circuit)

        val o1 = complete(circuit, perfect(circuit), honest)
        assertTrue(o1.xp.total > 0)
        assertEquals(1, o1.streakDays)
        now += day
        val c2 = gen(athletes.current()!!, Tier.INTERMEDIATE, CircuitMode.HYBRID)
        val o2 = complete(c2, perfect(c2), honest)
        assertEquals(2, o2.streakDays)
        assertTrue(o2.ratingAfter > start)
        assertEquals(2, athletes.current()!!.sessionsByCircuit["INTERMEDIATE:HYBRID"])

        val rivals = FakeRivals(RivalSimulator.seed(10, Random(1)))
        val duel = ChallengeRivalUseCase(athletes, rivals, clock, Random(2))
        val record = duel(rivals.current().first().id, AssessmentTest.PULL_UPS, 99.0)
        assertEquals(com.esf.calisthenics.core.model.DuelOutcome.WIN, record.outcome)
        assertTrue(record.ratingAfter > record.ratingBefore)
        assertTrue(rivals.current().first().rating < RivalSimulator.seed(10, Random(1)).first().rating)
    }

    @Test fun `completion caps each item at 150 percent`() {
        val c = CompleteWorkoutUseCase.completion(listOf(ItemResult("a", 10, 100), ItemResult("b", 10, 5)))
        assertEquals((1.5 + 0.5) / 2, c, 1e-9)
    }

    @Test fun `simulated circuit is shown but never saved`() = runTest {
        val athletes = FakeAthletes()
        val results = AssessmentTest.entries.associateWith { 20.0 }
        SubmitAssessmentUseCase(athletes, clock)("Anwar", results)
        val before = athletes.current()!!
        val sim = com.esf.calisthenics.core.domain.usecase.TestEvidence(
            com.esf.calisthenics.core.domain.challenge.SensorMode.POCKET,
            listOf(com.esf.calisthenics.core.domain.challenge.ReviewFlag.SIMULATED),
        )
        val out = VerifyLevelUseCase(athletes, clock)(results, mapOf(AssessmentTest.PULL_UPS to sim))
        assertTrue(out is VerifyOutcome.Verified)
        assertEquals(before, athletes.current())
        assertEquals(false, athletes.current()!!.verified)
    }
}
