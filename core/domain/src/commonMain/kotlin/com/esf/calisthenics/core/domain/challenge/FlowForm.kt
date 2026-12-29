package com.esf.calisthenics.core.domain.challenge

import com.esf.calisthenics.core.model.FlowDraft
import com.esf.calisthenics.core.model.FlowLog
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.SetForm
import kotlin.math.roundToInt

/**
 * What the reps of a set say about its form. Every rep is only compared with the other reps of the same set: the camera
 * stands somewhere else each time, so lengths of two trainings can't be compared.
 */
object FlowForm {
    /** [good]: praise, otherwise something to work on. */
    data class Note(val good: Boolean, val text: String)

    /** Fewer reps say nothing about a trend. */
    private const val ENOUGH = 6
    /** The part of the middle rep under which a rep is short. */
    private const val SHORT = 0.75
    private const val SHALLOWER = 0.85
    private const val SLOWER = 1.3
    private const val HIPS = 100

    /** Null for a hold, and for burpees, which have no single depth. */
    fun of(s: FlowSet): SetForm? {
        if (s.reps.isEmpty() || s.reps.any { it.depth <= 0 }) return null
        fun mille(x: Double) = (x * 1000).roundToInt()
        val marks = RepJudge.marks(s)
        return SetForm(
            ms = s.reps.map { (it.endMs - it.startMs).toInt() }, depth = s.reps.map { mille(it.depth) }, halves = s.halves,
            sag = if (s.move == FlowMove.PUSH_UP) s.reps.mapNotNull { it.sag }.takeIf { it.size > s.reps.size / 2 }?.let { mille(it.middle()) } else null,
            joints = JointRead.of(s),
            notes = marks.map { it.note }, lost = RepJudge.lost(marks).mapKeys { it.key.name }, why = marks.map { RepWhy.write(it.checks) }, unseen = RepJudge.unseen(s).map { it.name },
            lift = s.reps.map { r -> r.tempo?.let { mille(r.depth / it.upMs * 1000) } ?: 0 }.takeIf { l -> l.all { it > 0 } }.orEmpty(),
            print = MovementPrint.of(s, marks),
        )
    }

    private fun <T : Comparable<T>> List<T>.middle(): T = sorted()[size / 2]

    /** Seconds a rep takes. The first one is left out: it has the pause before the set in it. */
    fun pace(f: SetForm): Double? = f.ms.drop(1).takeIf { it.isNotEmpty() }?.let { it.middle() / 1000.0 }

    /** The reps, counted from 1, that were clearly shorter than the others. */
    fun shortReps(f: SetForm): List<Int> = if (f.depth.size < 4) emptyList() else f.depth.middle().let { m -> f.depth.indices.filter { f.depth[it] < SHORT * m }.map { it + 1 } }

    /** The end of the set divided by its beginning. */
    private fun trend(x: List<Int>): Double = (x.size / 3).let { k -> x.takeLast(k).average() / x.take(k).average() }

    fun notes(move: FlowMove, f: SetForm): List<Note> {
        val out = mutableListOf<Note>()
        val short = shortReps(f)
        val fade = if (f.depth.size >= ENOUGH) 1 - trend(f.depth) else 0.0
        when {
            fade > 1 - SHALLOWER -> out += Note(false, "The last reps were ${percent(fade)} shorter than the first ones. Stop the set there, or do an easier move for the last reps.")
            short.size == 1 -> out += Note(false, "Rep ${short[0]} was shorter than the others.")
            short.isNotEmpty() -> out += Note(false, "${short.size} reps were shorter than the others: ${short.joinToString(", ")}.")
        }
        if (f.halves > 0) out += Note(false, if (f.halves == 1) "1 half rep was not counted." else "${f.halves} half reps were not counted.")
        f.sag?.takeIf { move == FlowMove.PUSH_UP }?.let {
            if (it > HIPS) out += Note(false, "Your hips hung down. Squeeze your belly and your glutes to keep one straight line.")
            if (it < -HIPS) out += Note(false, "Your hips were too high. Keep one straight line from the shoulders to the feet.")
        }
        val slow = if (f.ms.size > ENOUGH) trend(f.ms.drop(1)) - 1 else 0.0
        if (out.isEmpty() && f.depth.size >= ENOUGH) out += Note(true, "Every rep went as far as the others.")
        if (slow > SLOWER - 1) out += Note(true, "You slowed down by ${percent(slow)} at the end: this set was hard for you.")
        return out
    }

    /** The one thing to work on next, or null when the set was fine. [joints]: also what the angles and the two sides say. */
    fun first(move: FlowMove, f: SetForm, joints: Boolean = true): Note? =
        ((if (joints) f.joints?.let { JointRead.notes(move, it) }.orEmpty() else emptyList()) + notes(move, f)).firstOrNull { !it.good }

    private fun percent(x: Double) = "${(x * 100).roundToInt()}%"
}

/** The Free Flow sets of the athlete, on this phone only: how each movement goes on over the trainings. */
object FlowHistory {
    /** Sets kept, and how many of the newest keep the measures of every rep. */
    const val MAX = 600
    const val MAX_FORMS = 120
    /** Prints take the most room: the newest ones stay, and the best one of every movement. */
    const val MAX_PRINTS = 24
    private const val MONTH_MS = 30 * 86_400_000L

    /** One movement in one training. */
    class Day(val atMillis: Long, val sets: List<FlowLog>) {
        val best: Int = sets.maxOf { it.count }
        val total: Int = sets.sumOf { it.count }
    }

    fun add(g: GrowthState, d: FlowDraft): GrowthState {
        val new = d.sets.filter { it.count > 0 && FlowWorkout.move(it.move) != null }.map { FlowLog(d.savedAt, it.move, it.count, it.seconds, it.form) }
        if (g.flow.any { it.atMillis == d.savedAt }) return g
        // The newest training first, its sets in the order they were done.
        val all = (new + g.flow).take(MAX)
        val best = all.filter { it.form?.print != null }.groupBy { it.move }.mapValues { (_, l) -> l.maxByOrNull { RepJudge.average(it.form!!) ?: 0 } }
        var prints = 0
        return g.copy(flow = all.mapIndexed { i, l ->
            val f = l.form
            when {
                f == null -> l
                l === best[l.move] -> l
                i >= MAX_FORMS -> l.copy(form = null)
                f.print != null && ++prints > MAX_PRINTS -> l.copy(form = f.copy(print = null))
                else -> l
            }
        })
    }

    /** The sets of [move] with a print, the newest first. */
    fun prints(g: GrowthState, move: FlowMove): List<FlowLog> = g.flow.filter { it.move == move.name && it.form?.print != null }

    /** The movements done so far, the last one first. */
    fun moves(g: GrowthState): List<FlowMove> = g.flow.map { it.move }.distinct().mapNotNull(FlowWorkout::move)

    /** The trainings with [move], the oldest first. */
    fun days(g: GrowthState, move: FlowMove): List<Day> =
        g.flow.filter { it.move == move.name }.groupBy { it.atMillis }.map { (at, sets) -> Day(at, sets) }.sortedBy { it.atMillis }

    /** Reps or seconds in the last 30 days, and in the 30 days before. */
    fun months(g: GrowthState, move: FlowMove, now: Long): Pair<Int, Int> {
        val mine = g.flow.filter { it.move == move.name }
        fun sum(from: Long, to: Long) = mine.filter { it.atMillis in from until to }.sumOf { it.count }
        return sum(now - MONTH_MS, now + 1) to sum(now - 2 * MONTH_MS, now - MONTH_MS)
    }
}
