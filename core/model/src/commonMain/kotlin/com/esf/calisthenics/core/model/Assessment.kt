package com.esf.calisthenics.core.model

import kotlinx.serialization.Serializable

/**
 * The seven assessment tests. [anchors] are the raw results that score 0, 25, 50, 75 and 100 points;
 * results in between are interpolated linearly. 25 ≈ Intermediate entry, 50 ≈ Advanced, 75+ ≈ Legend.
 */
enum class AssessmentTest(
    val title: String,
    val instructions: String,
    val unit: MeasureUnit,
    val domain: Domain,
    val quality: Quality,
    val weight: Double,
    val anchors: List<Double>,
) {
    PULL_UPS(
        "Max pull-ups",
        "Dead hang, overhand grip. Chin clearly over the bar, full lockout at the bottom. No kipping.",
        MeasureUnit.REPS, Domain.PULL, Quality.STRENGTH, 1.3, listOf(0.0, 5.0, 12.0, 20.0, 30.0),
    ),
    DIPS(
        "Max parallel-bar dips",
        "Shoulders below elbows at the bottom, full lockout at the top.",
        MeasureUnit.REPS, Domain.PUSH, Quality.STRENGTH, 1.1, listOf(0.0, 8.0, 20.0, 35.0, 50.0),
    ),
    PUSH_UPS(
        "Max push-ups",
        "Chest touches a fist-height target, body in one straight line, no rest at the top.",
        MeasureUnit.REPS, Domain.PUSH, Quality.ENDURANCE, 1.0, listOf(0.0, 15.0, 35.0, 55.0, 80.0),
    ),
    PISTOL_SQUATS(
        "Pistol squats (weaker leg)",
        "Full depth on one leg, heel down, no support. Count your weaker leg.",
        MeasureUnit.REPS, Domain.LEGS, Quality.STRENGTH, 0.9, listOf(0.0, 1.0, 5.0, 12.0, 20.0),
    ),
    L_SIT(
        "L-sit hold",
        "On parallettes or the floor, legs straight and parallel to the ground. Stop the clock when heels drop.",
        MeasureUnit.SECONDS, Domain.CORE, Quality.STRENGTH, 1.0, listOf(0.0, 5.0, 15.0, 30.0, 60.0),
    ),
    HOLLOW_HOLD(
        "Hollow body hold",
        "Lower back glued to the floor, arms overhead, legs straight and low.",
        MeasureUnit.SECONDS, Domain.CORE, Quality.ENDURANCE, 0.7, listOf(0.0, 20.0, 45.0, 90.0, 150.0),
    ),
    BURPEES_3MIN(
        "Burpees in 3 minutes",
        "Chest to floor, jump with hands overhead at the top. Count reps in 3:00.",
        MeasureUnit.REPS, Domain.ENDURANCE, Quality.ENDURANCE, 1.0, listOf(0.0, 30.0, 50.0, 70.0, 90.0),
    ),
}

@Serializable
data class TestScore(
    val test: AssessmentTest,
    val raw: Double,
    val score: Double,
    /** How it was measured (SensorMode name), null for self-report. */
    val mode: String? = null,
    /** ReviewFlag names raised on this result. */
    val flags: List<String> = emptyList(),
)

@Serializable
data class AssessmentResult(
    val scores: List<TestScore>,
    val composite: Double,
    val strengthScore: Double,
    val enduranceScore: Double,
    val tier: Tier,
    /** Tier the composite alone would give, before the balance floor was applied. */
    val compositeTier: Tier,
    val weakDomains: List<Domain>,
    val domainScores: Map<Domain, Double>,
    val initialRating: Int,
    val takenAtMillis: Long,
    /** Guessed from the three quick questions (see QuickStart), not tested. */
    val estimated: Boolean = false,
) {
    val recommendHybrid: Boolean get() = !estimated && kotlin.math.abs(strengthScore - enduranceScore) >= 15.0
}
