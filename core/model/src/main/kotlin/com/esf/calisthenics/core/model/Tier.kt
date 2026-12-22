package com.esf.calisthenics.core.model

/**
 * Athlete category. [minComposite] is the assessment composite score (0..100) needed,
 * [floor] is the lowest single-test score allowed (stops one huge lift from carrying a weak athlete),
 * [circuitRating] is the Elo rating of a circuit written for this tier.
 */
enum class Tier(
    val displayName: String,
    val minComposite: Double,
    val floor: Double,
    val circuitRating: Int,
    val baseXp: Int,
) {
    BEGINNER("Beginner", 0.0, 0.0, 900, 100),
    INTERMEDIATE("Intermediate", 35.0, 0.0, 1200, 150),
    ADVANCED("Advanced", 60.0, 25.0, 1500, 220),
    LEGEND("Legend", 85.0, 50.0, 1800, 300);

    fun next(): Tier? = entries.getOrNull(ordinal + 1)
    fun previous(): Tier? = entries.getOrNull(ordinal - 1)
}

/** Movement families. Assessment tests and exercises both belong to one. */
enum class Domain(val displayName: String) {
    PUSH("Push"),
    PULL("Pull"),
    LEGS("Legs"),
    CORE("Core"),
    ENDURANCE("Conditioning"),
}

enum class Quality { STRENGTH, ENDURANCE }

enum class MeasureUnit(val short: String) { REPS("reps"), SECONDS("s") }
