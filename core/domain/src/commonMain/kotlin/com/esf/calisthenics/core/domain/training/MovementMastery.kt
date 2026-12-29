package com.esf.calisthenics.core.domain.training

import com.esf.calisthenics.core.domain.skills.SkillPaths
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Domain
import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.MeasureUnit

/** One movement and how close the athlete's best round is to mastering it. */
data class MovementState(val exercise: Exercise, val best: Int, val goal: Int) {
    val mastered: Boolean get() = best >= goal
    val progress: Float get() = (best.toFloat() / goal).coerceIn(0f, 1f)
}

data class MovementTotals(val movements: List<MovementState>, val totalReps: Int, val totalHoldSeconds: Int) {
    val total: Int get() = movements.size
    val mastered: Int get() = movements.count { it.mastered }
    val tried: Int get() = movements.count { it.best > 0 }
    /** Domain to (mastered, all). */
    val byDomain: Map<Domain, Pair<Int, Int>> get() =
        Domain.entries.associateWith { d -> movements.filter { it.exercise.domain == d }.let { l -> l.count { it.mastered } to l.size } }
    /** Started but not mastered, closest first. */
    fun next(n: Int = 3): List<MovementState> = movements.filter { it.best > 0 && !it.mastered }.sortedByDescending { it.progress }.take(n)
}

/**
 * Every movement in the app, and how many the athlete masters. Mastered means one round at the goal for the
 * movement's level, from the workout log, a test or an unlocked skill. Doing easy moves never masters hard ones.
 * Moves the athlete created are not counted here, because anyone could add easy ones.
 */
object MovementMastery {
    private val reps = listOf(20, 12, 6, 3)
    private val seconds = listOf(45, 30, 15, 5)

    fun goal(x: Exercise): Int = when {
        x.id in SkillPaths.freestyleMoves -> SkillPaths.freestyleMoves.getValue(x.id)
        x.unit == MeasureUnit.SECONDS -> seconds[x.level.ordinal]
        else -> reps[x.level.ordinal]
    }

    fun of(a: Athlete): MovementTotals {
        val logs = a.workouts.flatMap { it.items }
        return MovementTotals(
            ExerciseCatalog.builtIn.filterNot { Mobility.has(it.id) }.map { MovementState(it, SkillPaths.best(a, it.id) ?: 0, goal(it)) },
            logs.filter { it.unit == MeasureUnit.REPS }.sumOf { it.total },
            logs.filter { it.unit == MeasureUnit.SECONDS }.sumOf { it.total },
        )
    }
}
