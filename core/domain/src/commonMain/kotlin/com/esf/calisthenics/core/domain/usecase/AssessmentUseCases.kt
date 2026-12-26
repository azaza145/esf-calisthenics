package com.esf.calisthenics.core.domain.usecase

import com.esf.calisthenics.core.domain.OpenEdition
import com.esf.calisthenics.core.domain.newId
import com.esf.calisthenics.core.domain.assessment.AssessmentEngine
import com.esf.calisthenics.core.domain.assessment.QuickStart
import com.esf.calisthenics.core.domain.repository.AthleteRepository
import com.esf.calisthenics.core.domain.repository.Clock
import com.esf.calisthenics.core.model.AssessmentResult
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Tier

/**
 * Self-reported assessment. We can't know the athlete really did those reps, so it only gives a
 * PROVISIONAL tier: Elo stays at the provisional 1000 and XP at 0 until the live verification circuit.
 * Once verified, the self-report can no longer change the tier (re-verify instead).
 */
class SubmitAssessmentUseCase(
    private val athletes: AthleteRepository,
    private val clock: Clock,
) {
    suspend operator fun invoke(name: String, results: Map<AssessmentTest, Double>): AssessmentResult =
        save(name, AssessmentEngine.evaluate(results, clock.nowMillis()))

    /** Three answers instead of seven tests, for someone who wants to train first (see QuickStart). */
    suspend fun quick(name: String, answers: com.esf.calisthenics.core.model.QuickAnswers): AssessmentResult = save(name, QuickStart.estimate(answers, clock.nowMillis()))

    private suspend fun save(name: String, result: AssessmentResult): AssessmentResult {
        val existing = athletes.current()
        val updated = when {
            existing == null -> Athlete(
                id = newId(),
                name = name.trim().ifBlank { "Athlete" },
                assessment = result,
                tier = result.tier,
                rating = Verification.PROVISIONAL_RATING,
                peakRating = Verification.PROVISIONAL_RATING,
                totalXp = 0,
                verified = false,
                startFactor = com.esf.calisthenics.core.domain.challenge.ConservativeStart.START,
            )
            existing.verified -> existing.copy(name = name.trim().ifBlank { existing.name })
            else -> existing.copy(
                name = name.trim().ifBlank { existing.name },
                assessment = result,
                tier = result.tier,
                body = existing.body?.testedNow(),
            )
        }
        athletes.save(updated)
        return result
    }
}

object Verification {
    const val PROVISIONAL_RATING = 1000
    const val REVERIFY_DAYS = 28
    const val REVERIFY_MS = REVERIFY_DAYS * 86_400_000L

    /** Rep tests (except the timed burpees) end after this long without a counted rep. */
    const val IDLE_END_SECONDS = 10
    const val BURPEE_SECONDS = 180
    const val REST_SECONDS = 120

    fun nextAllowedAtMillis(athlete: Athlete): Long? =
        athlete.verifiedAtMillis?.plus(REVERIFY_MS)

    fun canVerify(athlete: Athlete, nowMillis: Long): Boolean =
        OpenEdition.on || !athlete.verified || nowMillis >= (nextAllowedAtMillis(athlete) ?: 0L)

    /** The raw result that reaches the bottom of [tier] on [test]: shown as "to confirm" during verification. */
    fun confirmTarget(test: AssessmentTest, tier: Tier): Int =
        kotlin.math.ceil(AssessmentEngine.rawForScore(test, tier.minComposite)).toInt()
}

sealed interface VerifyOutcome {
    data class Verified(
        val result: AssessmentResult,
        val previousTier: Tier,
        val wasVerified: Boolean,
        val ratingBefore: Int,
        val ratingAfter: Int,
    ) : VerifyOutcome

    data class TooSoon(val nextAllowedAtMillis: Long) : VerifyOutcome
}

/**
 * Live verification circuit: the same 7 tests, done in the app with counters and timers.
 *  - Verified tier = AssessmentEngine on the live results.
 *  - First verification: Elo = 600 + 12 × composite. XP is untouched (only workouts and events give XP).
 *  - Re-verification (allowed every 28 days, also how you move up a tier) changes the tier only;
 *    the rating has to be earned, like in chess.
 */
/** How one live test was measured, and what the gate / checklist / safety stop raised. */
data class TestEvidence(
    val mode: com.esf.calisthenics.core.domain.challenge.SensorMode,
    val flags: List<com.esf.calisthenics.core.domain.challenge.ReviewFlag> = emptyList(),
)

class VerifyLevelUseCase(
    private val athletes: AthleteRepository,
    private val clock: Clock,
) {
    suspend operator fun invoke(
        results: Map<AssessmentTest, Double>,
        evidence: Map<AssessmentTest, TestEvidence> = emptyMap(),
    ): VerifyOutcome {
        val athlete = requireNotNull(athletes.current()) { "No athlete" }
        val now = clock.nowMillis()
        if (!Verification.canVerify(athlete, now)) {
            return VerifyOutcome.TooSoon(Verification.nextAllowedAtMillis(athlete)!!)
        }
        val base = AssessmentEngine.evaluate(results, now)
        // Anti-cheat: spikes in tap mode, skipped rests, and more than one tier up within a day.
        val tierJump = com.esf.calisthenics.core.domain.challenge.AntiCheat.isTierJump(athlete.tier, base.tier, athlete.verifiedAtMillis, now)
        val flagsByTest = AssessmentTest.entries.associateWith { t ->
            val ev = evidence[t] ?: TestEvidence(com.esf.calisthenics.core.domain.challenge.SensorMode.TAP)
            (ev.flags + com.esf.calisthenics.core.domain.challenge.AntiCheat.flagsFor(athlete, t, results.getValue(t), ev.mode) +
                listOfNotNull(com.esf.calisthenics.core.domain.challenge.ReviewFlag.TIER_JUMP.takeIf { tierJump && !ev.mode.trusted })).distinct()
        }
        val result = base.copy(scores = base.scores.map { s ->
            s.copy(mode = (evidence[s.test]?.mode ?: com.esf.calisthenics.core.domain.challenge.SensorMode.TAP).name, flags = flagsByTest.getValue(s.test).map { it.name })
        })
        // A new circuit replaces every open flag: each test is either clean now or flagged again.
        val reviewFlags = flagsByTest.flatMap { (t, fl) -> fl.filter { it.blocksRanking }.map { "${t.name}:${it.name}" } }
        val rating = if (athlete.verified) athlete.rating else result.initialRating
        // Debug simulator circuits are shown but never saved: they must not change tier, Elo or flags.
        val simulated = flagsByTest.values.any { com.esf.calisthenics.core.domain.challenge.ReviewFlag.SIMULATED in it }
        if (!simulated) athletes.save(
            athlete.copy(
                tier = result.tier,
                rating = rating,
                peakRating = if (athlete.verified) maxOf(athlete.peakRating, rating) else rating,
                verified = true,
                verifiedAtMillis = now,
                reviewFlags = reviewFlags,
                verification = result,
                verifications = listOf(result) + athlete.verifications,
                performances = PerformanceLog.forTests(results, now, com.esf.calisthenics.core.model.PerformanceSource.VERIFICATION, false) +
                    athlete.performances,
                body = athlete.body?.testedNow(),
                // Live numbers are more trustworthy than the self-report: circuits adapt to them from now on.
                assessment = result,
            ),
        )
        return VerifyOutcome.Verified(result, athlete.tier, athlete.verified, athlete.rating, rating)
    }
}

class ObserveAthleteUseCase(private val athletes: AthleteRepository) {
    operator fun invoke(): kotlinx.coroutines.flow.Flow<Athlete?> = athletes.athlete
}
