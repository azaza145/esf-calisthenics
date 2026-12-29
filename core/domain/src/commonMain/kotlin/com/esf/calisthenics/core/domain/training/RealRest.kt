package com.esf.calisthenics.core.domain.training

import com.esf.calisthenics.core.model.BlockFormat
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.SessionRun
import kotlin.math.roundToInt

/**
 * How long the athlete really rested, from the last rep of a round to the first rep of the next one. Only between rounds the phone
 * counted: the clock of the page says how long the rest should be, not how long it was.
 */
data class RealRest(/** The mean, in seconds. */ val seconds: Int, val planned: Int, /** Rests measured. */ val times: Int) {
    val text: String get() = "Real rest between sets: ${clock(seconds)}, measured ${if (times == 1) "once" else "$times times"}. The plan was ${clock(planned)}."

    companion object {
        /** Less is one set in two halves, more is a phone call. */
        private val REST_S = 5..1200

        fun of(c: Circuit, r: SessionRun): RealRest? {
            val found = mutableListOf<Pair<Int, Int>>()
            c.blocks.forEachIndexed { b, block ->
                // On the minute, or as many rounds as possible: no rest was asked for.
                if (block.restSeconds <= 0 || block.format == BlockFormat.EMOM || block.format == BlockFormat.AMRAP) return@forEachIndexed
                val rounds = r.countedLogs[b].orEmpty()
                for (n in 1 until r.roundsLogged(b)) {
                    // The first exercise of a round begins it, the last one ends it. A round counted in part says nothing about its edge.
                    val end = rounds[n - 1]?.get(block.items.lastIndex)?.to ?: continue
                    val start = rounds[n]?.get(0)?.from ?: continue
                    val s = ((start - end) / 1000).toInt()
                    if (s in REST_S) found += s to block.restSeconds
                }
            }
            if (found.isEmpty()) return null
            return RealRest(found.map { it.first }.average().roundToInt(), found.map { it.second }.average().roundToInt(), found.size)
        }

        fun clock(s: Int) = "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
    }
}
