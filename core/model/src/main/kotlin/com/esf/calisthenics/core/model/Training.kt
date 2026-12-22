package com.esf.calisthenics.core.model

import kotlinx.serialization.Serializable

@Serializable
data class Exercise(
    val id: String,
    val name: String,
    val domain: Domain,
    val unit: MeasureUnit,
    val cue: String,
)

enum class CircuitMode(val displayName: String, val tagline: String, val xpMultiplier: Double, val ratingBonus: Int) {
    STRENGTH("Strength", "Low reps, hard progressions, full rest", 1.0, 0),
    ENDURANCE("Endurance", "High volume, short rest, keep moving", 1.0, 0),
    HYBRID("Hybrid", "Strength block + conditioning finisher", 1.2, 50),
}

enum class BlockFormat(val displayName: String) {
    SETS("Straight sets"),
    CIRCUIT("Circuit"),
    EMOM("Every minute on the minute"),
    AMRAP("As many rounds as possible"),
}

@Serializable
data class CircuitItem(
    val exercise: Exercise,
    val target: Int,
    /** True when this slot was added or boosted because the athlete is weak in this domain. */
    val priority: Boolean = false,
)

@Serializable
data class CircuitBlock(
    val name: String,
    val format: BlockFormat,
    val rounds: Int,
    val restSeconds: Int,
    val items: List<CircuitItem>,
)

@Serializable
data class Circuit(
    val id: String,
    val name: String,
    val tier: Tier,
    val mode: CircuitMode,
    val blocks: List<CircuitBlock>,
    val baseXp: Int,
    /** Elo rating of this circuit: completing exactly the target scores a draw against it. */
    val rating: Int,
    val estimatedMinutes: Int,
)

/** What the athlete actually did for one item: total across all rounds. */
@Serializable
data class ItemResult(val exerciseId: String, val targetTotal: Int, val actualTotal: Int)
