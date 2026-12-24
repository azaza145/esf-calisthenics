package com.esf.calisthenics.core.domain.usecase

import com.esf.calisthenics.core.domain.OpenEdition
import com.esf.calisthenics.core.domain.elo.EloEngine
import com.esf.calisthenics.core.domain.repository.AthleteRepository
import com.esf.calisthenics.core.domain.repository.Clock
import com.esf.calisthenics.core.domain.repository.RivalRepository
import com.esf.calisthenics.core.domain.rivals.RivalSimulator
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.DuelOutcome
import com.esf.calisthenics.core.model.DuelRecord
import com.esf.calisthenics.core.model.LeaderboardEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlin.random.Random

/** Unverified athletes are not ranked: their tier and rating are only self-reported. */
class ObserveLeaderboardUseCase(
    private val athletes: AthleteRepository,
    private val rivals: RivalRepository,
) {
    operator fun invoke(): Flow<List<LeaderboardEntry>> =
        combine(athletes.athlete, rivals.rivals) { me, others ->
            val rows = others.map { LeaderboardEntry(0, it.id, it.name, it.country, it.rating, it.tier, false) } +
                listOfNotNull(me?.takeIf { OpenEdition.on || (it.verified && !it.underReview) }?.let { LeaderboardEntry(0, it.id, it.name, "YOU", it.rating, it.tier, true) })
            rows.sortedByDescending { it.rating }.mapIndexed { i, e -> e.copy(rank = i + 1) }
        }
}

/**
 * Head-to-head duel on one assessment test. The athlete enters their result; the rival's comes from
 * [RivalSimulator]. Higher result wins, equal is a draw. Both ratings move by Elo.
 */
class ChallengeRivalUseCase(
    private val athletes: AthleteRepository,
    private val rivals: RivalRepository,
    private val clock: Clock,
    private val random: Random = Random.Default,
) {
    suspend operator fun invoke(rivalId: String, test: AssessmentTest, yourResult: Double): DuelRecord {
        val me = requireNotNull(athletes.current()) { "No athlete" }
        check(OpenEdition.canCompete(me)) { "Verify your level before you duel" }
        val all = rivals.current()
        val rival = all.first { it.id == rivalId }
        val theirs = RivalSimulator.simulateResult(rival, test, random)
        val outcome = when {
            yourResult > theirs -> DuelOutcome.WIN
            yourResult < theirs -> DuelOutcome.LOSS
            else -> DuelOutcome.DRAW
        }
        val myNew = EloEngine.newRating(me.rating, me.ratedGames, rival.rating, outcome.score)
        val rivalNew = EloEngine.newRating(rival.rating, rival.ratedGames, me.rating, 1.0 - outcome.score)
        val record = DuelRecord(rival.id, rival.name, test, yourResult, theirs, outcome, me.rating, myNew, clock.nowMillis())

        athletes.save(
            me.copy(
                rating = myNew,
                peakRating = maxOf(me.peakRating, myNew),
                ratedGames = me.ratedGames + 1,
                duels = listOf(record) + me.duels,
                performances = PerformanceLog.forTests(mapOf(test to yourResult), record.atMillis, com.esf.calisthenics.core.model.PerformanceSource.DUEL, true) +
                    me.performances,
            ),
        )
        rivals.save(all.map {
            if (it.id == rival.id) it.copy(rating = rivalNew, ratedGames = it.ratedGames + 1, tier = RivalSimulator.tierForRating(rivalNew)) else it
        })
        return record
    }
}
