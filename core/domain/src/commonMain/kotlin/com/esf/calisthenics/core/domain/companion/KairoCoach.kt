package com.esf.calisthenics.core.domain.companion

import com.esf.calisthenics.core.domain.challenge.FlowForm
import com.esf.calisthenics.core.domain.challenge.FlowMove
import com.esf.calisthenics.core.domain.challenge.FlowWorkout
import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.FlowEntry
import com.esf.calisthenics.core.model.MeasureUnit

/**
 * What he says while they train together. In the athlete's break he does his own set of the next exercise: as many as the
 * athlete did in the round before, so they take turns like two people at one bar.
 */
object KairoCoach {
    private fun pick(turn: Int, vararg lines: String) = lines[turn.mod(lines.size)]

    /** How many he does in the break after [round] rounds: what the athlete did last, and never more than he can finish. */
    fun hisSet(x: Exercise, target: Int, logged: Int?, loopMillis: Int, breakSeconds: Int): KairoSet {
        val n = (logged?.takeIf { it > 0 } ?: target).coerceIn(1, if (x.unit == MeasureUnit.SECONDS) 30 else 15)
        return KairoSet.within(x, n, loopMillis, (breakSeconds - 6).coerceAtLeast(4) * 1000L)
    }

    /** Before the first round. */
    fun ready(x: Exercise, target: Int): String =
        pick(x.id.length, "You go first. $target, then I do mine.", "We take turns. Yours first, $target of them.", "$target. I'll watch, then it's my turn.")

    /** While the athlete works. Short: they are busy. */
    fun work(round: Int, rounds: Int): String = when {
        round == 1 -> pick(rounds, "Start slower than you want to.", "First round. Find the rhythm.")
        round == rounds -> pick(rounds, "Last one. Make it the cleanest.", "Last round, then we sit down.")
        else -> pick(round, "Same as before, just as clean.", "Breathe out on the hard part.", "Shoulders away from the ears.", "Stop one rep before it gets ugly.")
    }

    /** In the break, about the round that was just logged. */
    fun after(round: Int, x: Exercise, target: Int, logged: Int): String = when {
        logged <= 0 -> pick(round, "Nothing this time. Shake it out, we try again or we change the move.", "Zero is a number too. Take the longer break.")
        logged > target -> pick(round, "$logged. I asked for $target. Fine, now I have to.", "More than planned. Keep one in the tank for the next.")
        logged == target -> pick(round, "$logged. Clean. My turn.", "That's the plan. Rest, I'm on.", "$logged, as agreed. Watch me struggle.")
        else -> pick(round, "$logged is honest. I'll do $logged as well.", "It gets heavier now, that's normal. $logged from me too.", "$logged. Good moment to stop. My turn.")
    }

    /**
     * After a set the camera watched: one thing, the most useful one, never a list. [joints]: with what the angles and the two
     * sides say. Null when the set says nothing, like a hold or two reps.
     */
    fun watched(e: FlowEntry, turn: Int, joints: Boolean): String? {
        val m = FlowWorkout.move(e.move) ?: return null
        val f = e.form
        if (m.hold || f == null || f.depth.size < 4) return null
        val fix = FlowForm.first(m, f, joints) ?: return pick(turn, "${e.count}, and I have nothing to correct. Same again.", "Clean set. I looked for something and found nothing.", "${e.count} reps, all alike. That's the hard part.")
        return pick(turn, "One thing for the next set. ", "I saw something. ", "Good work. Next time: ") + fix.text
    }

    /** After a round of a workout with one or more filmed sets: the first thing to correct, and which exercise it is about. */
    fun watched(round: List<FlowEntry>, turn: Int, joints: Boolean): String? {
        val seen = round.filter { watched(it, turn, joints) != null }
        fun fault(e: FlowEntry) = FlowWorkout.move(e.move)?.let { m -> e.form?.let { FlowForm.first(m, it, joints) } }
        val e = seen.firstOrNull { fault(it) != null } ?: seen.firstOrNull() ?: return null
        val said = watched(e, turn, joints) ?: return null
        return if (round.size > 1) "${FlowWorkout.move(e.move)?.title}: $said" else said
    }

    /** At the end, on the page with the result. [completion] 0..1. */
    fun end(completion: Double, records: Int): String = when {
        records > 0 -> "A new best, and I was there. That goes on the wall."
        completion >= 0.95 -> pick(records, "Everything we planned. Go drink something.")
        completion >= 0.6 -> "Good work. The rest of it was never as important as coming."
        else -> "Short one. It still counts, and I mean it."
    }
}
