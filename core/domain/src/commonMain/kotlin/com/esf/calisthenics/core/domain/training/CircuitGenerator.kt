package com.esf.calisthenics.core.domain.training

import com.esf.calisthenics.core.domain.training.ExerciseLibrary.Slot
import com.esf.calisthenics.core.model.AssessmentResult
import com.esf.calisthenics.core.model.BlockFormat
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.CircuitBlock
import com.esf.calisthenics.core.model.CircuitItem
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.Domain
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.Tier
import kotlin.math.roundToInt

/**
 * Builds a circuit for a tier and a mode, adapted to one athlete.
 *
 * How it adapts:
 *  - Exercise choice: each slot uses the progression of the circuit's tier (see [ExerciseLibrary]).
 *  - Target size: each tier has a rep range per mode. Where the athlete sits inside their tier for that
 *    domain (domain score relative to the tier band) picks a point in the range.
 *  - Weak domains (lowest two from the assessment) get +1 set / are put first and flagged as priority.
 *  - Progressive overload: +5% targets per completed session of the same tier+mode, up to +30%.
 *  - Playing up: a circuit one tier above the athlete uses the low end of that tier's range.
 *  - Body: weight change since the test, joint-friendly swaps, rests and balance work (see [BodyFit]).
 *  - Equipment: a move that needs something the athlete doesn't have is replaced, and strong athletes who want it get
 *    added weight on their main lifts (see [GearFit]).
 *  - Sore joints: a move that loads one is replaced, and the circuit is no longer a rated game (see [JointCare]).
 *  - Auto-regulation: targets × [adjust] (see [AutoRegulation]), from how the last session really went.
 */
object CircuitGenerator {
    /** Sessions that still add 5% to the targets. */
    const val MAX_OVERLOAD_SESSIONS = 6
    /** A circuit without its jumps is easier, so it counts as a slightly weaker opponent. */
    const val LOW_IMPACT_RATING = 50
    /** So does a circuit with an easier move because the equipment was missing. Counted once, however many moves. */
    const val EASIER_GEAR_RATING = 50

    private data class Range(val low: Int, val high: Int)

    /** [reps, seconds] range for one round of one exercise, per mode, per tier. */
    private fun range(mode: CircuitMode, tier: Tier, unit: MeasureUnit, conditioning: Boolean): Range {
        val t = tier.ordinal
        return when {
            unit == MeasureUnit.SECONDS -> when (mode) {
                CircuitMode.STRENGTH -> Range(listOf(15, 10, 10, 10)[t], listOf(30, 20, 20, 20)[t])
                else -> Range(listOf(20, 20, 15, 15)[t], listOf(45, 40, 30, 30)[t])
            }
            conditioning -> Range(listOf(10, 12, 10, 8)[t], listOf(20, 25, 20, 15)[t])
            mode == CircuitMode.STRENGTH -> Range(listOf(5, 4, 3, 3)[t], listOf(10, 8, 6, 5)[t])
            mode == CircuitMode.ENDURANCE -> Range(listOf(8, 10, 8, 8)[t], listOf(15, 20, 15, 12)[t])
            else -> Range(listOf(6, 5, 4, 3)[t], listOf(10, 10, 8, 6)[t])
        }
    }

    /** 0..1 position of the athlete inside a tier band for a domain score. */
    internal fun positionInTier(domainScore: Double, tier: Tier): Double {
        val low = tier.minComposite
        val high = tier.next()?.minComposite ?: 100.0
        return ((domainScore - low) / (high - low)).coerceIn(0.0, 1.0)
    }

    fun sessionKey(tier: Tier, mode: CircuitMode) = "${tier.name}:${mode.name}"

    fun generate(
        tier: Tier,
        mode: CircuitMode,
        assessment: AssessmentResult?,
        athleteTier: Tier = tier,
        sessionsCompleted: Int = 0,
        adjust: Double = 1.0,
        fit: BodyFit = BodyFit.NONE,
        gear: GearFit = GearFit.NONE,
        care: JointCare = JointCare.NONE,
    ): Circuit {
        val weak = assessment?.weakDomains.orEmpty()
        val overload = 1.0 + 0.05 * sessionsCompleted.coerceIn(0, fit.maxOverloadSessions)
        var quieter = false
        var easier = false
        var spared = false
        val taken = mutableSetOf<String>()
        val playingUp = tier.ordinal > athleteTier.ordinal

        fun item(slot: Slot, mode: CircuitMode, conditioning: Boolean = false, heavy: Boolean = false): CircuitItem {
            val usual = ExerciseLibrary.exercise(slot, tier)
            val calm = if (fit.lowImpact) BodyFit.withoutJump(usual) ?: usual else usual
            if (calm.id != usual.id) quieter = true
            val possible = gear.fit(slot, calm, taken)
            if (possible.id != calm.id && possible.level < (ExerciseCatalog.find(calm.id) ?: calm).level) easier = true
            val lift = if (heavy) gear.weighted(slot, care::easy) else null
            val exercise = lift ?: care.swap(possible, tier, taken)
            val swapped = lift == null && exercise.id != possible.id
            if (swapped) spared = true
            taken += exercise.id
            val r = range(mode, tier, exercise.unit, conditioning)
            val pos = when {
                playingUp -> 0.0
                assessment == null -> 0.5
                else -> positionInTier(assessment.domainScores[slot.domain] ?: assessment.composite, tier)
            }
            val target = ((r.low + (r.high - r.low) * pos) * overload * adjust * fit.load(slot.domain)).roundToInt().coerceAtLeast(1)
            // An easier move in the place of a sore joint's one: more repetitions, or it would hardly be training.
            return CircuitItem(exercise, if (swapped) GearFit.amount(target, ExerciseCatalog.find(possible.id) ?: possible, exercise) else target, priority = slot.domain in weak)
        }

        fun List<CircuitItem>.weakFirst() = sortedByDescending { it.priority }

        val blocks: List<CircuitBlock> = when (mode) {
            CircuitMode.STRENGTH -> listOf(
                CircuitBlock(
                    "Main lifts", BlockFormat.SETS,
                    rounds = 4 + (if (weak.any { it == Domain.PUSH || it == Domain.PULL }) 1 else 0),
                    restSeconds = fit.restSeconds(listOf(90, 120, 150, 180)[tier.ordinal]),
                    items = listOf(item(Slot.PULL_MAIN, mode, heavy = true), item(Slot.PUSH_DIP, mode, heavy = true), item(Slot.LEGS, mode, heavy = true)).weakFirst(),
                ),
                CircuitBlock(
                    "Accessory", BlockFormat.SETS, rounds = 3, restSeconds = fit.restSeconds(90),
                    items = listOf(item(Slot.PUSH_MAIN, mode), item(Slot.PULL_ALT, mode), item(Slot.CORE_HOLD, mode)).weakFirst(),
                ),
            )
            CircuitMode.ENDURANCE -> listOf(
                CircuitBlock(
                    "Engine circuit", BlockFormat.CIRCUIT,
                    rounds = listOf(3, 4, 4, 5)[tier.ordinal] + (if (Domain.ENDURANCE in weak) 1 else 0),
                    restSeconds = fit.restSeconds(listOf(90, 75, 60, 45)[tier.ordinal]),
                    items = listOf(
                        item(Slot.PUSH_MAIN, mode), item(Slot.PULL_MAIN, mode), item(Slot.LEGS, mode),
                        item(Slot.CORE_DYNAMIC, mode), item(Slot.CONDITIONING, mode, conditioning = true),
                        item(Slot.CORE_HOLD, mode),
                    ).weakFirst(),
                ),
            )
            CircuitMode.HYBRID -> listOf(
                CircuitBlock(
                    "Strength EMOM", BlockFormat.EMOM, rounds = listOf(6, 8, 10, 12)[tier.ordinal], restSeconds = 0,
                    items = listOf(item(Slot.PULL_MAIN, CircuitMode.STRENGTH), item(Slot.PUSH_DIP, CircuitMode.STRENGTH)).weakFirst(),
                ),
                CircuitBlock(
                    "Conditioning AMRAP (12 min)", BlockFormat.AMRAP, rounds = listOf(3, 4, 5, 6)[tier.ordinal], restSeconds = 0,
                    items = listOf(
                        item(Slot.CONDITIONING, mode, conditioning = true), item(Slot.PUSH_MAIN, mode),
                        item(Slot.LEGS, mode), item(Slot.CONDITIONING_ALT, mode, conditioning = true),
                        item(Slot.CORE_DYNAMIC, mode),
                    ).weakFirst(),
                ),
            )
        } + if (!fit.balance) emptyList() else listOf(
            CircuitBlock(
                "Balance", BlockFormat.SETS, rounds = 2, restSeconds = 30,
                items = listOf(CircuitItem(requireNotNull(ExerciseCatalog.find("single_leg_reach")), 6)),
            ),
        )
        val minutes = blocks.sumOf { SessionScoring.estimatedSeconds(it) } / 60

        return Circuit(
            id = "${tier.name.lowercase()}-${mode.name.lowercase()}-${sessionsCompleted + 1}",
            name = "${tier.displayName} ${mode.displayName}",
            tier = tier,
            mode = mode,
            blocks = blocks,
            baseXp = (tier.baseXp * mode.xpMultiplier).roundToInt(),
            rating = tier.circuitRating + mode.ratingBonus - (if (quieter) LOW_IMPACT_RATING else 0) - (if (easier) EASIER_GEAR_RATING else 0),
            estimatedMinutes = minutes,
            easy = spared,
        )
    }
}
