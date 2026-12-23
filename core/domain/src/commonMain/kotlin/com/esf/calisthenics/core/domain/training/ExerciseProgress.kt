package com.esf.calisthenics.core.domain.training

import com.esf.calisthenics.core.model.Athlete

/** One workout's result on one exercise. */
data class ProgressPoint(val atMillis: Long, val bestRound: Int, val total: Int, val target: Int)

data class ExerciseStats(
    val exerciseId: String,
    /** Oldest first. */
    val points: List<ProgressPoint>,
) {
    val sessions: Int get() = points.size
    val best: Int? get() = points.maxOfOrNull { it.bestRound }
    val totalVolume: Int get() = points.sumOf { it.total }
    val last: ProgressPoint? get() = points.lastOrNull()
    /** Last best round minus the first one: how far this move has come. */
    val gain: Int? get() = if (points.size < 2) null else points.last().bestRound - points.first().bestRound
}

/** Per-exercise history built from the logged workouts. */
object ExerciseProgress {
    fun stats(athlete: Athlete, exerciseId: String): ExerciseStats = ExerciseStats(
        exerciseId,
        athlete.workouts.asReversed().flatMap { w ->
            w.items.filter { it.exerciseId == exerciseId }.map { ProgressPoint(w.atMillis, it.bestRound, it.total, it.target) }
        },
    )

    /** Every exercise the athlete has trained, most sessions first. */
    fun trained(athlete: Athlete): List<ExerciseStats> =
        athlete.workouts.flatMap { w -> w.items.map { it.exerciseId } }.distinct()
            .map { stats(athlete, it) }
            .sortedByDescending { it.sessions }
}
