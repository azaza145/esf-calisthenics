package com.esf.calisthenics.core.domain.companion

import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.MeasureUnit
import kotlin.math.ceil

/**
 * One set of Kairo's, rep by rep. He is human about it: the first reps are smooth, the last ones take longer, and he stops
 * at [amount]. The same clock moves his body and the number on the screen, so the two always agree.
 *
 * [loopMillis] is the length of the movement's own loop (see MoveGuide): most loops hold one rep, some one for each side.
 */
class KairoSet(val exercise: Exercise, val amount: Int, val loopMillis: Int) {
    class Moment(/** Where the movement is, in its own milliseconds. It runs on from rep to rep, because the 3D shows some movements in pairs. */ val loop: Int, val done: Int, /** 0 (fresh) to 1 (the last rep). */ val effort: Float, val over: Boolean)

    val timed: Boolean = exercise.unit == MeasureUnit.SECONDS
    private val perLoop = if (exercise.id in BOTH_SIDES) 2 else 1
    private val loops = if (timed) 0 else ceil(amount.toDouble() / perLoop).toInt()
    /** When each loop is over, from the start of the set. */
    private val ends: LongArray = LongArray(loops).also { e ->
        var t = 0L
        for (i in 0 until loops) { t += (loopMillis * slower(i)).toLong(); e[i] = t }
    }
    val totalMillis: Long = if (timed) amount * 1000L else ends.lastOrNull() ?: 0L

    /** Fresh for the first 60 % of a set, then slower and slower, up to 1.6 times as long. Two reps don't tire anybody. */
    private fun slower(loop: Int): Float = 1f + 0.6f * effortAt((loop + 1f) / loops) * ((amount - 2) / 4f).coerceIn(0f, 1f)

    private fun effortAt(done: Float): Float = ((done - 0.6f) / 0.4f).coerceIn(0f, 1f)

    fun at(millis: Long): Moment {
        val t = millis.coerceIn(0, totalMillis)
        val over = t >= totalMillis
        if (timed) return Moment(if (over) 0 else t.toInt(), (t / 1000).toInt(), effortAt(t.toFloat() / totalMillis), over)
        if (over) return Moment(0, amount, 1f, true)
        val i = ends.indexOfFirst { t < it }
        val from = if (i == 0) 0L else ends[i - 1]
        val into = (t - from).toFloat() / (ends[i] - from)
        val done = (i * perLoop + if (perLoop == 2 && into >= 0.5f) 1 else 0).coerceAtMost(amount)
        return Moment(i * loopMillis + (into * loopMillis).toInt().coerceAtMost(loopMillis - 1), done, effortAt(done.toFloat() / amount), false)
    }

    companion object {
        /** Movements whose loop does the left and then the right side. */
        internal val BOTH_SIDES = setOf(
            "archer_pushup", "ring_archer_pushup", "ring_archer_pullup", "cossack_squat", "jump_lunge", "dead_bug", "bicycle_crunch", "russian_twist",
            "windshield_wiper", "high_knees", "butt_kicks", "mountain_climber", "march_in_place", "step_jack", "crab_toe_touch", "handstand_shoulder_tap",
        )

        /** The longest set of up to [amount] that is over [within] milliseconds later. At least one rep, or five seconds. */
        fun within(exercise: Exercise, amount: Int, loopMillis: Int, within: Long): KairoSet {
            var n = amount
            val least = if (exercise.unit == MeasureUnit.SECONDS) minOf(5, amount) else 1
            while (n > least) { val s = KairoSet(exercise, n, loopMillis); if (s.totalMillis <= within) return s; n-- }
            return KairoSet(exercise, least, loopMillis)
        }
    }
}
