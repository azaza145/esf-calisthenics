package com.esf.calisthenics.core.domain.challenge

import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.CountCheck
import com.esf.calisthenics.core.model.SessionRun
import kotlin.math.abs

/**
 * What the phone learned about counting this athlete. After every workout the count of each set is laid next to the number the
 * athlete saved. That gives two things: how good the counter is for them, and what their own reps are like, exercise by exercise.
 * It never changes a number by itself. It only says when a number looks wrong.
 */
object CountBook {
    const val MAX = 400
    /** Sets before anything is said. */
    private const val LEARNED = 3
    /** The sets that say how the athlete does an exercise now. */
    private const val LATELY = 10

    fun checks(c: Circuit, r: SessionRun, now: Long): List<CountCheck> = r.countedLogs.flatMap { (b, rounds) ->
        rounds.flatMap { (n, items) ->
            items.mapNotNull { (i, count) ->
                val x = c.blocks.getOrNull(b)?.items?.getOrNull(i)?.exercise ?: return@mapNotNull null
                val kept = r.logs[b]?.getOrNull(n)?.getOrNull(i) ?: return@mapNotNull null
                // Taps are the athlete's own count.
                if (count.mode == SensorMode.TAP.name || count.value <= 0) null else CountCheck(x.id, count.mode, count.value, kept, now, count.repMs)
            }
        }
    }

    fun add(book: List<CountCheck>, new: List<CountCheck>): List<CountCheck> = (new + book).take(MAX)

    private fun of(book: List<CountCheck>, exerciseId: String, mode: SensorMode) = book.filter { it.exerciseId == exerciseId && it.mode == mode.name }.take(LATELY)

    /** The usual time of a rep, from the sets whose count was right. */
    fun usualRep(book: List<CountCheck>, exerciseId: String, mode: SensorMode): Long? =
        of(book, exerciseId, mode).filter { it.counted == it.kept }.mapNotNull { it.repMs }.takeIf { it.size >= LEARNED }?.sorted()?.let { it[it.size / 2] }

    /** Something to look at before the number is saved, or null. */
    fun doubt(book: List<CountCheck>, exerciseId: String, mode: SensorMode, repMs: Long?): String? {
        val usual = usualRep(book, exerciseId, mode)
        if (usual != null && repMs != null) {
            val ratio = repMs.toDouble() / usual
            // A counter that takes the way down and the way up for two reps shows reps half as long, one that misses every second rep twice as long.
            if (ratio < 0.6 || ratio > 1.7) return "your reps usually take ${tenths(usual)} s and these took ${tenths(repMs)} s, so please check the number"
        }
        val off = of(book, exerciseId, mode).take(LEARNED).map { it.kept - it.counted }
        if (off.size == LEARNED && off.distinct().size == 1 && off[0] != 0) return "you changed the last $LEARNED counts by ${if (off[0] > 0) "+" else "−"}${abs(off[0])}, so please check the number"
        return null
    }

    private fun tenths(ms: Long) = "${(ms + 50) / 1000}.${(ms + 50) / 100 % 10}"

    /** One line of the athlete's own record. */
    data class Own(val exerciseId: String, val mode: SensorMode, val sets: Int, val same: Int, val near: Int)

    fun own(book: List<CountCheck>): List<Own> = book.groupBy { it.exerciseId to it.mode }.mapNotNull { (k, l) ->
        val mode = SensorMode.entries.firstOrNull { it.name == k.second } ?: return@mapNotNull null
        Own(k.first, mode, l.size, l.count { it.counted == it.kept }, l.count { abs(it.counted - it.kept) <= 1 })
    }.sortedByDescending { it.sets }
}

/** How well the counters did on recordings of real people, as in docs/POCKET_COUNTING.md and docs/FREE_FLOW.md. Change them together. */
object CountProof {
    /** Sets right within one rep, of all sets. */
    data class Row(val what: String, val pocket: Pair<Int, Int>?, val camera: Pair<Int, Int>?)

    val rows = listOf(
        Row("Squats", 83 to 83, 62 to 62), Row("Push-ups", 77 to 84, 62 to 65), Row("Jumping jacks", 67 to 77, 56 to 57),
        Row("Sit-ups", 51 to 65, 60 to 65), Row("Lunges, within one pair", 79 to 80, 60 to 62), Row("Rows, presses, raises with dumbbells", null, 238 to 244),
    )
    const val HOW = "Measured on public recordings of real people who trained with a phone in the pocket and in front of a camera. The rules were chosen with the help of these recordings, so expect a little less."
    val unproven = listOf(
        "Pull-ups, dips, burpees and muscle-ups: nobody has recorded them for us yet. They were only tried with made-up signals.",
        "Holds, skills and every other exercise: tried with the body of the app, not with people.",
        "Joint angles: one camera is often 15 to 30° off.",
        "Energy: a range from your time, weight and effort. No phone measures it.",
    )
}
