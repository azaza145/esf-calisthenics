package com.esf.calisthenics.core.domain.training

import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete

/** One workout's result on one exercise. */
data class ProgressPoint(val atMillis: Long, val bestRound: Int, val total: Int, val target: Int, val loadKg: Double = 0.0)

data class ExerciseStats(
    val exerciseId: String,
    /** Oldest first. */
    val points: List<ProgressPoint>,
    /** Best result on the matching assessment test (initial assessment or any verification). */
    val testBest: Int? = null,
) {
    val overallBest: Int? get() = listOfNotNull(best, testBest).maxOrNull()
    val sessions: Int get() = points.size
    val best: Int? get() = points.maxOfOrNull { it.bestRound }
    /** The heaviest added weight with at least one repetition done. */
    val heaviestKg: Double? get() = points.filter { it.loadKg > 0 && it.bestRound > 0 }.maxOfOrNull { it.loadKg }
    val totalVolume: Int get() = points.sumOf { it.total }
    val last: ProgressPoint? get() = points.lastOrNull()
    /** Last best round minus the first one: how far this move has come. */
    val gain: Int? get() = if (points.size < 2) null else points.last().bestRound - points.first().bestRound
}

/** Per-exercise history built from the logged workouts. */
object ExerciseProgress {
    /** The library move each assessment test measures (burpees are a 3-minute total, not a set). */
    fun testFor(exerciseId: String): AssessmentTest? = when (exerciseId) {
        "pullup" -> AssessmentTest.PULL_UPS
        "bar_dip" -> AssessmentTest.DIPS
        "pushup" -> AssessmentTest.PUSH_UPS
        "pistol_squat" -> AssessmentTest.PISTOL_SQUATS
        "l_sit" -> AssessmentTest.L_SIT
        "hollow_hold" -> AssessmentTest.HOLLOW_HOLD
        else -> null
    }

    fun stats(athlete: Athlete, exerciseId: String): ExerciseStats {
        val test = testFor(exerciseId)
        val testBest = test?.let { t ->
            (listOfNotNull(athlete.assessment?.takeIf { !it.estimated }, athlete.verification) + athlete.verifications)
                .flatMap { it.scores }.filter { it.test == t }.maxOfOrNull { it.raw }?.toInt()
        }
        return ExerciseStats(
            exerciseId,
            athlete.workouts.asReversed().flatMap { w ->
                w.items.filter { it.exerciseId == exerciseId }.map { ProgressPoint(w.atMillis, it.bestRound, it.total, it.target, it.loadKg) }
            },
            testBest?.takeIf { it > 0 },
        )
    }

    /** Every exercise the athlete has trained, most sessions first. */
    fun trained(athlete: Athlete): List<ExerciseStats> =
        athlete.workouts.flatMap { w -> w.items.map { it.exerciseId } }.distinct()
            .map { stats(athlete, it) }
            .sortedByDescending { it.sessions }
}
