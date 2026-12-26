package com.esf.calisthenics.core.domain.training

import com.esf.calisthenics.core.model.BlockFormat
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.CircuitBlock
import com.esf.calisthenics.core.model.WorkoutRecord

/** What was really done in one block: the items' target/actual totals and how long the block took. */
data class BlockResult(
    val blockIndex: Int,
    val targetTotals: List<Int>,
    val actualTotals: List<Int>,
    /** Seconds from the block's first timer start to its last logged round; null if it was never timed. */
    val actualSeconds: Int?,
    /** Best single round per item (most reps / longest hold in one go); null if not tracked. */
    val bestRounds: List<Int>? = null,
)

data class SessionScore(
    /** Mean of per-item actual/target, each capped at 150%. */
    val completion: Double,
    /** Item-weighted mean of the block time factors (SETS blocks count as 1.0). */
    val timeFactor: Double,
    /** completion × timeFactor: this is what XP and Elo use. */
    val effectiveCompletion: Double,
    val elapsedSeconds: Int,
    val estimatedSeconds: Int,
    /** Session shorter than 50% of the estimate while claiming 100%+: no Elo, XP halved. */
    val suspicious: Boolean,
)

/**
 * Time is part of the test.
 *
 *  - Estimated time of a block: EMOM = rounds × 60 s, AMRAP = 12:00,
 *    SETS/CIRCUIT = (rounds × (items + rest/60) + 1) minutes, the same estimate the Train screen shows.
 *  - Block time factor (CIRCUIT, AMRAP, EMOM only) = clamp(estimated / actual, 0.8, 1.2):
 *    faster than planned is worth up to +20%, slower costs up to −20%. SETS ignore time (rest is recovery).
 *  - Session time factor = mean of block factors weighted by item count.
 *  - effectiveCompletion = completion × timeFactor.
 *  - Suspicious: whole session under 50% of the estimate with completion ≥ 100%.
 */
object SessionScoring {
    const val MAX_ITEM_COMPLETION = 1.5
    const val MIN_TIME_FACTOR = 0.8
    const val MAX_TIME_FACTOR = 1.2
    const val SUSPICIOUS_FRACTION = 0.5
    const val AMRAP_SECONDS = 12 * 60

    fun estimatedSeconds(block: CircuitBlock): Int = block.plannedSeconds ?: when (block.format) {
        BlockFormat.EMOM -> block.rounds * 60
        BlockFormat.AMRAP -> AMRAP_SECONDS
        else -> (block.rounds * (block.items.size + block.restSeconds / 60) + 1) * 60
    }

    fun estimatedSeconds(circuit: Circuit): Int = circuit.blocks.sumOf { estimatedSeconds(it) }

    fun isTimed(format: BlockFormat): Boolean = format != BlockFormat.SETS

    fun timeFactor(estimatedSeconds: Int, actualSeconds: Int): Double {
        if (actualSeconds <= 0) return MAX_TIME_FACTOR
        return (estimatedSeconds.toDouble() / actualSeconds).coerceIn(MIN_TIME_FACTOR, MAX_TIME_FACTOR)
    }

    fun completion(targets: List<Int>, actuals: List<Int>): Double {
        val ratios = targets.indices.filter { targets[it] > 0 }
            .map { (actuals.getOrElse(it) { 0 }.toDouble() / targets[it]).coerceIn(0.0, MAX_ITEM_COMPLETION) }
        return if (ratios.isEmpty()) 0.0 else ratios.average()
    }

    fun score(circuit: Circuit, blocks: List<BlockResult>, elapsedSeconds: Int): SessionScore {
        val completion = completion(blocks.flatMap { it.targetTotals }, blocks.flatMap { it.actualTotals })

        var weighted = 0.0
        var weight = 0
        blocks.forEach { r ->
            val block = circuit.blocks[r.blockIndex]
            val n = block.items.size
            val factor = if (isTimed(block.format) && r.actualSeconds != null) {
                timeFactor(estimatedSeconds(block), r.actualSeconds)
            } else 1.0
            weighted += factor * n
            weight += n
        }
        val timeFactor = if (weight == 0) 1.0 else weighted / weight
        val estimated = estimatedSeconds(circuit)
        val suspicious = completion >= 1.0 && elapsedSeconds < estimated * SUSPICIOUS_FRACTION
        return SessionScore(
            completion = completion,
            timeFactor = timeFactor,
            effectiveCompletion = completion * timeFactor,
            elapsedSeconds = elapsedSeconds,
            estimatedSeconds = estimated,
            suspicious = suspicious,
        )
    }
}

/**
 * Auto-regulation: the next circuit of the same tier+mode is scaled by how the last one really went.
 * multiplier = clamp(last effective completion, 0.85, 1.15), applied on top of progressive overload.
 * A suspicious session does not move it.
 */
object AutoRegulation {
    const val MIN = 0.85
    const val MAX = 1.15

    fun multiplier(lastEffectiveCompletion: Double): Double = lastEffectiveCompletion.coerceIn(MIN, MAX)
}

enum class SessionAdvice(val message: String) {
    READY_TO_REVERIFY("Your last 5 sessions average 130%+. You're ready to re-verify for the next tier."),
    TRAIN_TIER_DOWN("Your last 5 sessions average 70% or less. Consider training one tier down for a while."),
}

/** Rolling average of the last 5 sessions' effective completion. */
object SessionEvaluator {
    const val WINDOW = 5
    const val UP = 1.30
    const val DOWN = 0.70

    fun rollingAverage(workouts: List<WorkoutRecord>): Double? {
        val recent = workouts.filterNot { it.suspicious }.take(WINDOW)
        return if (recent.size < WINDOW) null else recent.map { it.effective }.average()
    }

    fun advice(workouts: List<WorkoutRecord>): SessionAdvice? {
        val avg = rollingAverage(workouts) ?: return null
        return when {
            avg >= UP -> SessionAdvice.READY_TO_REVERIFY
            avg <= DOWN -> SessionAdvice.TRAIN_TIER_DOWN
            else -> null
        }
    }
}
