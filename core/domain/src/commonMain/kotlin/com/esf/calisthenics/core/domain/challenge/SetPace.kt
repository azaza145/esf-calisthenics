package com.esf.calisthenics.core.domain.challenge

import kotlin.math.roundToInt

/**
 * How fast a set went, from the moments of its reps. [repMs]: the usual time from one rep to the next, with the rest between them.
 * [slower]: how much longer the last third took than the first, in percent; less than 0 for a set that got faster.
 */
data class SetPace(val repMs: Long, val slower: Int) {
    val text: String get() {
        val tenths = (repMs / 100.0).roundToInt()
        val each = "${tenths / 10}.${tenths % 10} s a rep"
        return when {
            slower >= NOTABLE -> "$each, $slower% slower at the end"
            slower <= -NOTABLE -> "$each, ${-slower}% faster at the end"
            else -> "$each, steady"
        }
    }

    companion object {
        private const val NOTABLE = 15
        /** Fewer reps than this say nothing about a pace. */
        private const val LEAST = 6

        fun of(events: List<RepEvent>): SetPace? {
            val at = events.filter { it.counted }.map { it.atMs }.sorted()
            if (at.size < LEAST) return null
            val gaps = at.zipWithNext { a, b -> b - a }.filter { it > 0 }
            if (gaps.size < LEAST - 1) return null
            val third = gaps.size / 3
            val first = gaps.take(third).average()
            val last = gaps.takeLast(third).average()
            return SetPace(gaps.sorted()[gaps.size / 2], ((last / first - 1) * 100).roundToInt())
        }
    }
}
