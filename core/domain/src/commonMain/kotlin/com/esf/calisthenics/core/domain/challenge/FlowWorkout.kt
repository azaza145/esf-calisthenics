package com.esf.calisthenics.core.domain.challenge

import com.esf.calisthenics.core.domain.training.BlockResult
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.model.BlockFormat
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.CircuitBlock
import com.esf.calisthenics.core.model.CircuitItem
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.Domain
import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.FlowDraft
import com.esf.calisthenics.core.model.FlowEntry
import com.esf.calisthenics.core.model.MeasureUnit
import kotlin.math.roundToInt

/**
 * A finished Free Flow training as a workout of the athlete's own: XP, streak and history of every exercise, never Elo,
 * because nothing was asked of them beforehand and the names can be corrected.
 */
object FlowWorkout {
    const val NAME = "Free Flow"
    /** How long a training that was not saved can be taken up again. */
    const val KEEP_MS = 6 * 3_600_000L
    private const val MAX_XP = 120
    /** Longer pauses are not training time. */
    private const val LONGEST_REST_S = 180

    class Finished(val circuit: Circuit, val results: List<BlockResult>, val elapsedSeconds: Int)

    fun move(name: String): FlowMove? = FlowMove.entries.firstOrNull { it.name == name }

    fun exercise(m: FlowMove): Exercise =
        m.exercise?.let { ExerciseCatalog.find(it) }
            ?: Exercise("flow_${m.name.lowercase()}", m.title, Domain.CORE, if (m.hold) MeasureUnit.SECONDS else MeasureUnit.REPS, "", custom = true)

    fun entry(s: FlowSet) = FlowEntry(s.move.name, s.count, ((s.endMs - s.startMs) / 1000).toInt().coerceAtLeast(1), FlowForm.of(s))

    /** The athlete puts a name right. Marks and print were made for another movement, unless both are the same to the camera. */
    fun rename(e: FlowEntry, m: FlowMove): FlowEntry {
        val same = setOf(FlowMove.PULL_UP.name, FlowMove.CHIN_UP.name)
        val keep = e.move == m.name || e.move in same && m.name in same
        return e.copy(move = m.name, form = if (keep) e.form else e.form?.copy(notes = emptyList(), lost = emptyMap(), why = emptyList(), unseen = emptyList(), print = null))
    }

    /** "Push-ups 12", or "Plank 0:40". */
    fun label(e: FlowEntry): String {
        val m = move(e.move) ?: return "?"
        return "${m.title} ${if (m.hold) "${e.count / 60}:${(e.count % 60).toString().padStart(2, '0')}" else e.count.toString()}"
    }

    /** [lastWorkout]: when the newest workout was saved. A training closed right after it was saved must not count twice. */
    fun resumable(d: FlowDraft?, now: Long, lastWorkout: Long? = null): FlowDraft? =
        d?.takeIf { it.sets.isNotEmpty() && now - it.savedAt in 0..KEEP_MS && (lastWorkout == null || lastWorkout < it.savedAt) }

    /** Null when nothing was counted. */
    fun finish(d: FlowDraft): Finished? {
        val sets = d.sets.filter { it.count > 0 && move(it.move) != null }
        if (sets.isEmpty()) return null
        val byMove = sets.groupBy { move(it.move)!! }
        val work = sets.sumOf { it.seconds }
        val elapsed = ((d.savedAt - d.startedAt) / 1000).toInt().coerceIn(work, work + sets.size * LONGEST_REST_S)
        val exercises = byMove.keys.map(::exercise)
        val tier = exercises.maxOf { it.level }
        val conditioning = exercises.count { it.domain == Domain.ENDURANCE }
        val minutes = (elapsed / 60.0).roundToInt().coerceAtLeast(1)
        val circuit = Circuit(
            id = "flow_${d.startedAt}", name = NAME, tier = tier,
            mode = if (conditioning == 0) CircuitMode.STRENGTH else if (conditioning == exercises.size) CircuitMode.ENDURANCE else CircuitMode.HYBRID,
            blocks = byMove.entries.map { (m, done) ->
                CircuitBlock(
                    m.title, BlockFormat.SETS, done.size, 60, listOf(CircuitItem(exercise(m), done.maxOf { it.count })),
                    plannedSeconds = elapsed / byMove.size,
                )
            },
            // Paid like a workout of the athlete's own, by the time it took.
            baseXp = (minutes * 4 + exercises.size * 3).coerceAtMost(MAX_XP),
            rating = tier.circuitRating, estimatedMinutes = minutes, custom = true,
        )
        // What was done is what was asked: there was no target.
        val results = byMove.values.mapIndexed { i, done ->
            val total = done.sumOf { it.count }
            BlockResult(i, listOf(total), listOf(total), null, listOf(done.maxOf { it.count }))
        }
        return Finished(circuit, results, elapsed)
    }
}
