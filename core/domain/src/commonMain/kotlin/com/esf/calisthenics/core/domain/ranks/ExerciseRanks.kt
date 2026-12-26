package com.esf.calisthenics.core.domain.ranks

import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import kotlin.math.ceil
import kotlin.math.max

/** One row of the per-exercise rank table: best result, current rank (0..5) and the next target. */
data class ExerciseRank(
    val test: AssessmentTest,
    val best: Double?,
    /** 0 = unranked, 1..5 = rank I..V. */
    val rank: Int,
    /** Result needed for each rank I..V. */
    val targets: List<Double>,
) {
    val nextTarget: Double? get() = targets.getOrNull(rank)
    val roman: String get() = ExerciseRanks.roman(rank)
}

/**
 * Five ranks per assessment exercise, derived from the scoring anchors so they line up with the tiers:
 * I = half of Intermediate entry (or Intermediate entry when that is a single rep), II = Intermediate, III = Advanced, IV = Legend entry, V = the 100-point mark.
 */
object ExerciseRanks {
    private val NUMERALS = listOf("—", "I", "II", "III", "IV", "V")

    fun roman(rank: Int): String = NUMERALS[rank.coerceIn(0, 5)]

    fun targets(test: AssessmentTest): List<Double> {
        val a = test.anchors
        val half = max(1.0, ceil(a[1] / 2))
        // When Intermediate entry is already 1 rep (e.g. pistols), split the Intermediate–Advanced gap instead.
        return if (half < a[1]) listOf(half, a[1], a[2], a[3], a[4])
        else listOf(a[1], ceil((a[1] + a[2]) / 2), a[2], a[3], a[4])
    }

    fun rankFor(test: AssessmentTest, value: Double?): Int =
        if (value == null) 0 else targets(test).count { value >= it }

    /** Best measured result per test across the assessment and every verification. */
    fun bests(athlete: Athlete): Map<AssessmentTest, Double> {
        val all = listOfNotNull(athlete.assessment?.takeIf { !it.estimated }, athlete.verification) + athlete.verifications
        return all.flatMap { it.scores }
            .groupBy { it.test }
            .mapValues { (_, s) -> s.maxOf { it.raw } }
    }

    fun table(athlete: Athlete): List<ExerciseRank> {
        val bests = bests(athlete)
        return AssessmentTest.entries.map { t ->
            val b = bests[t]
            ExerciseRank(t, b, rankFor(t, b), targets(t))
        }
    }
}
