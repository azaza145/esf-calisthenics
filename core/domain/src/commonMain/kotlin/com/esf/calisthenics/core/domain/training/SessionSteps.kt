package com.esf.calisthenics.core.domain.training

import com.esf.calisthenics.core.model.BlockFormat
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.SessionRun

/** What one tap does to a workout under way, wherever the tap comes from: the page, the pill, the lock screen or the widget. */
enum class SessionStep { START_BLOCK, NEXT_EXERCISE, ROUND_DONE, END_REST }

/** A workout under way in a few words, for places with room for little more. */
data class SessionLine(
    val title: String,
    val detail: String,
    /** The one button, or null when the workout has to be finished inside the app. */
    val step: SessionStep?,
    val button: String,
    /** App-clock time at which the rest ends, while resting. */
    val restUntil: Long?,
    /** Rounds done of all the rounds, 0 to 1. */
    val progress: Float,
)

object SessionSteps {
    private fun targets(c: Circuit, block: Int) = c.blocks[block].items.map { it.target }

    /** Goes to the next block, or ends the workout after the last one. */
    fun advance(c: Circuit, r: SessionRun, now: Long): SessionRun =
        if (r.block + 1 < c.blocks.size) r.copy(block = r.block + 1, draft = targets(c, r.block + 1), measured = emptyMap(), counted = emptyMap(), item = 0, restUntil = null)
        else r.copy(restUntil = null, endedAt = now)

    /** Writes down the round being done, then: rest, the next block, or the end. */
    fun logRound(c: Circuit, r: SessionRun, now: Long): SessionRun {
        val b = r.block
        val block = c.blocks[b]
        val start = r.blockStartedAt[b] ?: now
        val rounds = r.logs[b].orEmpty() + listOf(r.draft)
        val measured = if (r.measured.isEmpty()) r.measuredLogs else r.measuredLogs + (b to (r.measuredLogs[b].orEmpty() + (rounds.lastIndex to r.measured)))
        val counted = if (r.counted.isEmpty()) r.countedLogs else r.countedLogs + (b to (r.countedLogs[b].orEmpty() + (rounds.lastIndex to r.counted)))
        // EMOM: a round "ends" on its minute even if the reps were done early.
        val endedAt = if (block.format == BlockFormat.EMOM) maxOf(now, start + rounds.size * 60_000L) else now
        val next = r.copy(
            logs = r.logs + (b to rounds), measured = emptyMap(), measuredLogs = measured, counted = emptyMap(), countedLogs = counted, blockEndedAt = r.blockEndedAt + (b to endedAt),
            draft = targets(c, b), item = 0,
        )
        if (block.format != BlockFormat.AMRAP && rounds.size >= block.rounds) return advance(c, next, now)
        return next.copy(
            restUntil = when (block.format) {
                BlockFormat.EMOM -> (start + rounds.size * 60_000L).takeIf { it > now }
                BlockFormat.AMRAP -> null
                else -> (now + block.restSeconds * 1000L).takeIf { block.restSeconds > 0 }
            },
        )
    }

    /** AMRAP: the 12:00 ran out, or the athlete stops. */
    fun endAmrap(c: Circuit, r: SessionRun, now: Long): SessionRun {
        val start = r.blockStartedAt[r.block] ?: now
        return advance(c, r.copy(blockEndedAt = r.blockEndedAt + (r.block to minOf(now, start + SessionScoring.AMRAP_SECONDS * 1000L))), now)
    }

    /** Changes with every step. A button drawn before the last one is out of date, and tapping it twice must not count twice. */
    fun stamp(r: SessionRun): String = "${r.startedAt}/${r.block}/${r.roundsLogged(r.block)}/${r.item}/${r.blockStarted(r.block)}/${r.restUntil != null}"

    fun take(step: SessionStep, c: Circuit, r: SessionRun, now: Long): SessionRun {
        if (r.endedAt != null) return r
        return when (step) {
            SessionStep.START_BLOCK -> if (r.blockStarted(r.block)) r else r.copy(blockStartedAt = r.blockStartedAt + (r.block to now))
            SessionStep.END_REST -> r.copy(restUntil = null)
            SessionStep.NEXT_EXERCISE -> r.copy(item = (r.item + 1).coerceAtMost(c.blocks[r.block].items.lastIndex))
            SessionStep.ROUND_DONE -> if (amrapOver(c, r, now)) endAmrap(c, r, now) else logRound(c, r, now)
        }
    }

    private fun amrapOver(c: Circuit, r: SessionRun, now: Long): Boolean {
        val start = r.blockStartedAt[r.block] ?: return false
        return c.blocks[r.block].format == BlockFormat.AMRAP && now - start >= SessionScoring.AMRAP_SECONDS * 1000L
    }

    fun line(c: Circuit, r: SessionRun): SessionLine {
        val block = c.blocks[r.block]
        val done = c.blocks.withIndex().sumOf { (i, b) -> r.roundsLogged(i).coerceAtMost(b.rounds) }
        val progress = done.toFloat() / c.blocks.sumOf { it.rounds }.coerceAtLeast(1)
        val round = r.roundsLogged(r.block) + 1
        val where = (if (c.blocks.size > 1) "Block ${r.block + 1} of ${c.blocks.size} · " else "") + "Round $round of ${maxOf(round, block.rounds)}"
        val item = block.items.getOrNull(r.item) ?: block.items.last()
        val reps = "${r.draft.getOrNull(r.item) ?: item.target} ${item.exercise.unit.short}"
        return when {
            r.endedAt != null -> SessionLine("Your workout is done", "Open the app to save it", null, "Open", null, progress)
            !r.blockStarted(r.block) -> SessionLine(block.name, "Ready when you are", SessionStep.START_BLOCK, "Start", null, progress)
            r.restUntil != null -> SessionLine("Rest", "Then ${block.items.first().exercise.name} · $where", SessionStep.END_REST, "Go on", r.restUntil, progress)
            r.item < block.items.lastIndex -> SessionLine("${item.exercise.name} · $reps", where, SessionStep.NEXT_EXERCISE, "Next: ${block.items[r.item + 1].exercise.name}", null, progress)
            else -> SessionLine("${item.exercise.name} · $reps", where, SessionStep.ROUND_DONE, "Round done", null, progress)
        }
    }
}
