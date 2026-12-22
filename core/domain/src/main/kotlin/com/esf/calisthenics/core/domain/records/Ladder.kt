package com.esf.calisthenics.core.domain.records

import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.PerformanceEntry
import kotlin.math.ceil

/** How close a personal best is to the world record. */
enum class LadderLevel(val displayName: String, val minPercent: Double) {
    ROOKIE("Rookie", 0.0),
    STREET("Street", 10.0),
    CITY("City", 25.0),
    NATIONAL("National", 40.0),
    CONTINENTAL("Continental", 60.0),
    WORLD_CLASS("World-class", 80.0),
    WORLD_RECORD("WORLD RECORD", 100.0);

    fun next(): LadderLevel? = entries.getOrNull(ordinal + 1)

    companion object {
        fun of(percent: Double): LadderLevel = entries.last { percent >= it.minPercent }
    }
}

data class PersonalBest(
    val recordId: String,
    val value: Double,
    val atMillis: Long,
    val selfReported: Boolean,
    /** Chronological: every attempt that was a new best at the time (for the progress chart). */
    val progression: List<PerformanceEntry>,
    val attempts: Int,
)

data class LadderRow(
    val record: WorldRecord,
    val best: PersonalBest?,
) {
    val percent: Double get() = best?.let { Ladder.percent(it.value, record.value) } ?: 0.0
    val level: LadderLevel? get() = best?.let { LadderLevel.of(percent) }
    /** Units still needed to reach the next level, or null at the top / before any attempt. */
    val toNext: Pair<LadderLevel, Int>? get() = best?.let { Ladder.toNextLevel(it.value, record.value) }
}

object Ladder {
    fun percent(best: Double, worldRecord: Double): Double = if (worldRecord <= 0) 0.0 else best / worldRecord * 100.0

    /** The next level and how many more reps/seconds it needs. */
    fun toNextLevel(best: Double, worldRecord: Double): Pair<LadderLevel, Int>? {
        val next = LadderLevel.of(percent(best, worldRecord)).next() ?: return null
        val needed = ceil(worldRecord * next.minPercent / 100.0 - 1e-9) - best
        return next to needed.toInt().coerceAtLeast(1)
    }

    fun personalBests(athlete: Athlete): Map<String, PersonalBest> =
        athlete.performances.filter { it.recordId != null }.groupBy { it.recordId!! }.mapValues { (id, list) ->
            val chrono = list.sortedBy { it.atMillis }
            val progression = mutableListOf<PerformanceEntry>()
            chrono.forEach { e -> if (progression.isEmpty() || e.value > progression.last().value) progression += e }
            val top = progression.last()
            PersonalBest(id, top.value, top.atMillis, top.selfReported, progression, list.size)
        }

    /** [officialOnly]: null = all, true = Guinness only, false = unofficial only. */
    fun rows(athlete: Athlete, officialOnly: Boolean? = null): List<LadderRow> {
        val bests = personalBests(athlete)
        return WorldRecords.all
            .filter { officialOnly == null || it.official == officialOnly }
            .map { LadderRow(it, bests[it.id]) }
            .sortedWith(compareByDescending<LadderRow> { it.best != null }.thenByDescending { it.percent })
    }

    /** Average % of world record over every record the athlete has a result on, each capped at 100. Null before any. */
    fun planetScore(athlete: Athlete): Double? {
        val bests = personalBests(athlete)
        if (bests.isEmpty()) return null
        return bests.map { (id, pb) -> percent(pb.value, WorldRecords.byId(id).value).coerceAtMost(100.0) }.average()
    }
}
