package com.esf.calisthenics.core.domain.usecase

import com.esf.calisthenics.core.domain.OpenEdition
import com.esf.calisthenics.core.domain.systemMillis
import com.esf.calisthenics.core.domain.elo.EloEngine
import com.esf.calisthenics.core.domain.events.BattleEvents
import com.esf.calisthenics.core.domain.events.EventBoardEntry
import com.esf.calisthenics.core.domain.repository.AthleteRepository
import com.esf.calisthenics.core.domain.repository.Clock
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.EventKind
import kotlin.random.Random

/** This week's events in the athlete's (verified) tier division, with their entry if any. */
class WeeklyEventsUseCase(private val clock: Clock) {
    operator fun invoke(athlete: Athlete): List<EventBoardEntry> {
        val week = BattleEvents.weekOf(clock.nowMillis())
        return BattleEvents.kindsFor(week).map { kind ->
            val key = BattleEvents.key(kind, week, athlete.tier)
            EventBoardEntry(kind, week, key, athlete.events.firstOrNull { it.key == key })
        }
    }
}

class EnterEventUseCase(
    private val athletes: AthleteRepository,
    private val clock: Clock,
) {
    suspend operator fun invoke(kind: EventKind): String {
        val athlete = requireNotNull(athletes.current()) { "No athlete" }
        check(OpenEdition.canCompete(athlete)) { "Verify your level to enter battle events" }
        check(OpenEdition.on || !athlete.underReview) { "A result is under review: redo it in a sensor or camera mode to enter events" }
        val now = clock.nowMillis()
        val week = BattleEvents.weekOf(now)
        require(kind in BattleEvents.kindsFor(week)) { "${kind.title} is not running this week" }
        val key = BattleEvents.key(kind, week, athlete.tier)
        if (athlete.events.none { it.key == key }) {
            val run = BattleEvents.createRun(kind, week, athlete.tier, athlete.name, athlete.rating, now)
            athletes.save(athlete.copy(events = listOf(run) + athlete.events))
        }
        return key
    }
}

data class EventMatchOutcome(
    val result: BattleEvents.RoundResult,
    val ratingBefore: Int,
    val ratingAfter: Int,
    val badge: String?,
)

class PlayEventMatchUseCase(
    private val athletes: AthleteRepository,
    private val random: Random = Random.Default,
    private val clock: Clock = Clock { systemMillis() },
) {
    suspend operator fun invoke(key: String, raws: Map<AssessmentTest, Double>): EventMatchOutcome {
        val athlete = requireNotNull(athletes.current()) { "No athlete" }
        check(OpenEdition.canCompete(athlete)) { "Verify your level to enter battle events" }
        check(OpenEdition.on || !athlete.underReview) { "A result is under review: redo it in a sensor or camera mode to enter events" }
        val run = athlete.events.first { it.key == key }
        val result = BattleEvents.playRound(run, BattleEvents.score(run.kind, raws), random)
        val newRating = EloEngine.newRating(athlete.rating, athlete.ratedGames, result.rivalRating, if (result.won) 1.0 else 0.0)
        val updatedRun = result.run.copy(ratingAfter = newRating)
        val badge = if (updatedRun.status == com.esf.calisthenics.core.model.EventStatus.CHAMPION) BattleEvents.championBadge(updatedRun) else null
        athletes.save(
            athlete.copy(
                rating = newRating,
                peakRating = maxOf(athlete.peakRating, newRating),
                ratedGames = athlete.ratedGames + 1,
                totalXp = athlete.totalXp + result.xp,
                events = athlete.events.map { if (it.key == key) updatedRun else it },
                badges = if (badge != null) listOf(badge) + athlete.badges else athlete.badges,
                performances = PerformanceLog.forTests(raws, clock.nowMillis(), com.esf.calisthenics.core.model.PerformanceSource.EVENT, false) +
                    athlete.performances,
            ),
        )
        return EventMatchOutcome(result.copy(run = updatedRun), athlete.rating, newRating, badge)
    }
}
