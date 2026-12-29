package com.esf.calisthenics.core.domain.usecase

import com.esf.calisthenics.core.domain.OpenEdition
import com.esf.calisthenics.core.domain.newId
import com.esf.calisthenics.core.domain.elo.EloEngine
import com.esf.calisthenics.core.domain.growth.Pauses
import com.esf.calisthenics.core.domain.growth.TrainingDays
import com.esf.calisthenics.core.domain.repository.AthleteRepository
import com.esf.calisthenics.core.domain.repository.Clock
import com.esf.calisthenics.core.domain.training.AutoRegulation
import com.esf.calisthenics.core.domain.training.BlockResult
import com.esf.calisthenics.core.domain.training.CircuitGenerator
import com.esf.calisthenics.core.domain.training.SessionAdvice
import com.esf.calisthenics.core.domain.training.SessionEvaluator
import com.esf.calisthenics.core.domain.training.SessionScore
import com.esf.calisthenics.core.domain.training.SessionScoring
import com.esf.calisthenics.core.domain.xp.XpBreakdown
import com.esf.calisthenics.core.domain.xp.XpEngine
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.ItemResult
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.WorkoutRecord

class GenerateCircuitUseCase {
    operator fun invoke(athlete: Athlete, tier: Tier, mode: CircuitMode): Circuit {
        val key = CircuitGenerator.sessionKey(tier, mode)
        return CircuitGenerator.generate(
            tier = tier,
            mode = mode,
            assessment = athlete.assessment,
            athleteTier = athlete.tier,
            sessionsCompleted = athlete.sessionsByCircuit[key] ?: 0,
            // Conservative start: unverified athletes begin at 65% of their self-report.
            adjust = (athlete.circuitMultipliers[key] ?: 1.0) * com.esf.calisthenics.core.domain.challenge.ConservativeStart.factor(athlete),
            fit = com.esf.calisthenics.core.domain.training.BodyFit.of(athlete),
            gear = com.esf.calisthenics.core.domain.training.GearFit.of(athlete),
            care = com.esf.calisthenics.core.domain.training.JointCare.of(athlete),
        )
    }

    /** Tiers the athlete may pick: their own, one below (deload) and, once verified, one above (play up). */
    fun selectableTiers(athlete: Athlete): List<Tier> =
        if (OpenEdition.on) Tier.entries
        else listOfNotNull(athlete.tier.previous(), athlete.tier, if (athlete.verified) athlete.tier.next() else null)
}

data class WorkoutOutcome(
    val score: SessionScore,
    val xp: XpBreakdown,
    val levelBefore: Int,
    val levelAfter: Int,
    val ratingBefore: Int,
    val ratingAfter: Int,
    val streakDays: Int,
    val personalRecord: Boolean,
    /** Multiplier the next circuit of this tier+mode will use. */
    val nextMultiplier: Double,
    val advice: SessionAdvice?,
    /** Rating has caught up with the next tier's circuits: time to re-verify. */
    val readyForReassessment: Boolean,
    /** Null when the session was not a gate. */
    val gateCleared: Boolean? = null,
    val boss: com.esf.calisthenics.core.domain.story.Boss? = null,
    /** The words of the day, written from this session's results. */
    val message: com.esf.calisthenics.core.domain.story.WorkoutMessage,
) {
    val completion: Double get() = score.completion
}

class CompleteWorkoutUseCase(
    private val athletes: AthleteRepository,
    private val clock: Clock,
) {
    companion object {
        private const val DAY_MS = 86_400_000L

        /** Mean of per-item actual/target, each capped at 150%. */
        fun completion(results: List<ItemResult>): Double =
            SessionScoring.completion(results.map { it.targetTotal }, results.map { it.actualTotal })

        /** The streak with a workout [today]. Days paused for an injury or an illness and chosen rest days don't break it. */
        fun nextStreak(a: Athlete, today: Long): Int {
            val last = a.lastWorkoutEpochDay ?: return 1
            return when {
                last == today -> a.streakDays.coerceAtLeast(1)
                last < today && TrainingDays.missedDays(a, last, today).isEmpty() -> a.streakDays + 1
                else -> 1
            }
        }
    }

    suspend operator fun invoke(circuit: Circuit, blocks: List<BlockResult>, elapsedSeconds: Int, rpe: Int? = null, rest: com.esf.calisthenics.core.domain.training.RealRest? = null): WorkoutOutcome {
        val now = clock.nowMillis()
        val today = now / DAY_MS
        // Training again ends a pause, and on a rest day it makes up for a missed training day.
        val athlete = TrainingDays.settle(Pauses.end(requireNotNull(athletes.current()) { "No athlete" }, today), today)
        val score = SessionScoring.score(circuit, blocks, elapsedSeconds)
        val effective = score.effectiveCompletion
        val streak = nextStreak(athlete, today)

        val best = athlete.workouts.filter { it.tier == circuit.tier && it.mode == circuit.mode && !it.suspicious && !it.custom }
            .maxOfOrNull { it.effective }
        // Self-built circuits: XP only. Their targets are chosen by the athlete, so they are never rated games.
        // Neither is a circuit made easier for a sore joint: nobody should push one to save their Elo.
        val unrated = circuit.custom || circuit.easy
        val rated = !score.suspicious && !unrated
        val pr = rated && best != null && effective > best
        val baseXp = XpEngine.workoutXp(circuit, effective, streak, pr)
        val xp = if (score.suspicious) baseXp.halved() else baseXp

        // A suspicious session is not a rated game.
        val newRating = if (!rated) athlete.rating
        else EloEngine.workoutRating(athlete.rating, athlete.ratedGames, circuit.rating, score.completion, effective)
        val key = CircuitGenerator.sessionKey(circuit.tier, circuit.mode)
        val sessions = athlete.sessionsByCircuit[key] ?: 0
        // Only honest sessions that hit the target push the overload forward or re-tune the targets.
        val newSessions = if (rated && effective >= 1.0) sessions + 1 else sessions
        val oldMultiplier = athlete.circuitMultipliers[key] ?: 1.0
        val newMultiplier = if (!rated) oldMultiplier else AutoRegulation.multiplier(effective)

        val record = WorkoutRecord(
            id = newId(),
            circuitName = circuit.name,
            tier = circuit.tier,
            mode = circuit.mode,
            completion = score.completion,
            xpGained = xp.total,
            ratingBefore = athlete.rating,
            ratingAfter = newRating,
            atMillis = now,
            elapsedSeconds = elapsedSeconds,
            effectiveCompletion = effective,
            timeFactor = score.timeFactor,
            suspicious = score.suspicious,
            custom = unrated,
            restSeconds = rest?.seconds,
            restPlanned = rest?.planned,
            gateId = circuit.id.takeIf { com.esf.calisthenics.core.domain.story.Gates.isGate(it) },
            items = blocks.flatMap { r ->
                circuit.blocks[r.blockIndex].items.mapIndexed { i, item ->
                    com.esf.calisthenics.core.model.ExerciseLog(
                        item.exercise.id, item.exercise.name, item.exercise.unit,
                        r.targetTotals.getOrElse(i) { 0 }, r.actualTotals.getOrElse(i) { 0 },
                        r.bestRounds?.getOrNull(i) ?: 0,
                        item.exercise.loadKg,
                    )
                }
            },
        )
        // Best single rounds on record movements (logged by the athlete, so self-reported). Rushed sessions don't count.
        val entries = if (score.suspicious) emptyList() else record.items.mapNotNull { log ->
            com.esf.calisthenics.core.domain.records.WorldRecords.forExercise(log.exerciseId)?.takeIf { log.bestRound > 0 }?.let {
                com.esf.calisthenics.core.model.PerformanceEntry(
                    recordId = it, value = log.bestRound.toDouble(), elapsedSeconds = elapsedSeconds, atMillis = now,
                    source = com.esf.calisthenics.core.model.PerformanceSource.WORKOUT, selfReported = true,
                )
            }
        }
        val updated = athlete.copy(
            totalXp = athlete.totalXp + xp.total,
            rating = newRating,
            peakRating = maxOf(athlete.peakRating, newRating),
            ratedGames = if (!rated) athlete.ratedGames else athlete.ratedGames + 1,
            streakDays = streak,
            lastWorkoutEpochDay = today,
            sessionsByCircuit = athlete.sessionsByCircuit + (key to newSessions),
            circuitMultipliers = athlete.circuitMultipliers + (key to newMultiplier),
            workouts = listOf(record) + athlete.workouts,
            performances = entries + athlete.performances,
            startFactor = if (!rated) athlete.startFactor
            else com.esf.calisthenics.core.domain.challenge.ConservativeStart.next(athlete.startFactor, effective, rpe),
        )
        athletes.save(updated)

        val nextTier = athlete.tier.next()
        return WorkoutOutcome(
            score = score,
            xp = xp,
            levelBefore = XpEngine.progress(athlete.totalXp).level,
            levelAfter = XpEngine.progress(updated.totalXp).level,
            ratingBefore = athlete.rating,
            ratingAfter = newRating,
            streakDays = streak,
            personalRecord = pr,
            nextMultiplier = newMultiplier,
            advice = SessionEvaluator.advice(updated.workouts),
            readyForReassessment = athlete.verified && nextTier != null && newRating >= nextTier.circuitRating - 100,
            gateCleared = record.gateId?.let { com.esf.calisthenics.core.domain.story.Gates.cleared(record) },
            boss = record.gateId?.let { com.esf.calisthenics.core.domain.story.Gates.boss(it) },
            message = com.esf.calisthenics.core.domain.story.WorkoutWords.after(athlete, record, streak),
        )
    }
}
