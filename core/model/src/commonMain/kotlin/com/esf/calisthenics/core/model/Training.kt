package com.esf.calisthenics.core.model

import kotlinx.serialization.Serializable

@Serializable
data class Exercise(
    val id: String,
    val name: String,
    val domain: Domain,
    val unit: MeasureUnit,
    val cue: String,
    val equipment: Equipment = Equipment.NONE,
    /** Lowest tier this move suits. */
    val level: Tier = Tier.BEGINNER,
    val muscles: List<Muscle> = emptyList(),
    /** Static or dynamic skill (lever, planche, handstand…) rather than a volume exercise. */
    val skill: Boolean = false,
    /** Created by the athlete. */
    val custom: Boolean = false,
    /** Needed besides [equipment]: a belt or vest, a band. */
    val alsoNeeds: List<Equipment> = emptyList(),
    /** Added weight in kilos for this set. 0 = bodyweight. */
    val loadKg: Double = 0.0,
) {
    val equipmentName: String get() = (listOf(equipment) + alsoNeeds).filter { it != Equipment.NONE }.joinToString(" + ") { it.displayName }.ifEmpty { Equipment.NONE.displayName }
    fun uses(e: Equipment): Boolean = equipment == e && (e != Equipment.NONE || alsoNeeds.isEmpty()) || e in alsoNeeds
    /** Made to be done with added weight. */
    val weighted: Boolean get() = Equipment.WEIGHT in alsoNeeds || equipment == Equipment.BARBELL
}

enum class Equipment(val displayName: String) {
    NONE("No equipment"),
    BAR("Pull-up bar"),
    DIP_BARS("Parallel bars"),
    PARALLETTES("Parallettes"),
    RINGS("Rings"),
    BENCH("Bench / box"),
    BAND("Band"),
    WALL("Wall"),
    WEIGHT("Belt or vest with weight"),
    BARBELL("Barbell"),
    POLE("Vertical pole"),
    WALL_BARS("Wall bars"),
    ROPE("Climbing rope"),
    AB_WHEEL("Ab wheel"),
    JUMP_ROPE("Jump rope"),
}

/**
 * What the athlete can train with. Null on the athlete until they say so: the workouts then assume a full park, as before.
 */
@Serializable
data class GearProfile(
    val owned: Set<Equipment> = emptySet(),
    /** Added weight instead of bodyweight only, where the athlete is strong enough. */
    val addWeight: Boolean = false,
    /** The heaviest weight they can add, in kilos. */
    val maxKg: Double = 20.0,
)

enum class Muscle(val displayName: String) {
    CHEST("Chest"), BACK("Back"), SHOULDERS("Shoulders"), BICEPS("Biceps"), TRICEPS("Triceps"),
    FOREARMS("Forearms"), ABS("Abs"), OBLIQUES("Obliques"), LOWER_BACK("Lower back"),
    GLUTES("Glutes"), QUADS("Quads"), HAMSTRINGS("Hamstrings"), CALVES("Calves"), FULL_BODY("Full body"),
}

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
    /** How long the block takes, when the usual estimate doesn't fit (see SessionScoring). */
    val plannedSeconds: Int? = null,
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
    /** Built by the athlete: earns XP but is not a rated game (targets are self-chosen). */
    val custom: Boolean = false,
    /** Has easier exercises to spare a sore joint: XP as usual, but not a rated game. */
    val easy: Boolean = false,
)

/** What the athlete actually did for one item: total across all rounds. */
@Serializable
data class ItemResult(val exerciseId: String, val targetTotal: Int, val actualTotal: Int)
