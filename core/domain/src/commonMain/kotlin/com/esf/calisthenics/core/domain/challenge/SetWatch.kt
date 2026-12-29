package com.esf.calisthenics.core.domain.challenge

import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.FlowEntry
import com.esf.calisthenics.core.model.MeasureUnit

/**
 * Looks at the form of a set that something else counts: the camera of a normal workout, where the exercise is known.
 * It measures like Free Flow does and never changes the count. When it recognises less than most of the reps it says nothing.
 */
class SetWatch private constructor(private val move: FlowMove) {
    private val flow = FlowCounter()

    /** [lm]: smoothed landmarks in real proportions. */
    fun feed(lm: List<Landmark>, t: Long) = flow.feed(lm, t)

    /** What was seen of a set of [counted] reps, or null when that isn't enough to say something about it. */
    fun seen(counted: Int): FlowEntry? =
        (flow.sets + listOfNotNull(flow.set)).filter { it.move == move }.maxByOrNull { it.count }
            ?.takeIf { it.count >= LEAST && it.count >= counted * MOST }?.let(FlowWorkout::entry)?.let { e -> e.copy(form = e.form?.copy(print = null)) }

    /** The set under way, for the marks on the picture. */
    val live: FlowSet? get() = flow.set?.takeIf { it.move == move }

    companion object {
        private const val LEAST = 4
        private const val MOST = 0.7

        /** Null for a hold, and for an exercise that Free Flow doesn't know. */
        fun of(x: Exercise): SetWatch? = move(x)?.let { SetWatch(it) }

        fun move(x: Exercise): FlowMove? {
            if (x.unit == MeasureUnit.SECONDS) return null
            FlowMove.entries.firstOrNull { it.exercise == x.id && !it.hold }?.let { return if (it == FlowMove.CHIN_UP) FlowMove.PULL_UP else it }
            // The same movement with another grip, on rings or with weight.
            return when (WorkoutCounting.plan(x).pose) {
                PoseExercise.PUSH_UP -> FlowMove.PUSH_UP
                PoseExercise.DIP -> FlowMove.DIP
                PoseExercise.PULL_UP -> FlowMove.PULL_UP
                PoseExercise.SQUAT -> FlowMove.PISTOL
                else -> null
            }
        }
    }
}
