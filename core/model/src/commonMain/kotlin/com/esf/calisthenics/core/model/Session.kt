package com.esf.calisthenics.core.model

import kotlinx.serialization.Serializable

/**
 * A session being done live. Times are app-clock millis.
 * [logs]: block -> rounds -> what was done per item in that round.
 */
@Serializable
data class SessionRun(
    val startedAt: Long,
    val block: Int = 0,
    val blockStartedAt: Map<Int, Long> = emptyMap(),
    val blockEndedAt: Map<Int, Long> = emptyMap(),
    val logs: Map<Int, List<List<Int>>> = emptyMap(),
    /** The round being done now, prefilled with the targets. */
    val draft: List<Int> = emptyList(),
    /** Items of the round being done now that the phone counted itself: item -> how (a sensor mode). */
    val measured: Map<Int, String> = emptyMap(),
    /** The same for the logged rounds: block -> round -> items. */
    val measuredLogs: Map<Int, Map<Int, Map<Int, String>>> = emptyMap(),
    /** The same rounds with what the phone counted and when, also where the athlete then put the number right. */
    val counted: Map<Int, PhoneCount> = emptyMap(),
    val countedLogs: Map<Int, Map<Int, Map<Int, PhoneCount>>> = emptyMap(),
    /** The exercise of the round the athlete is at: they are shown one at a time. */
    val item: Int = 0,
    val restUntil: Long? = null,
    /** How the athlete chose to have the whole workout counted (a CountBy name). */
    val countBy: String? = null,
    /** Set when the session moves to review: the total stopwatch stops here. */
    val endedAt: Long? = null,
) {
    fun roundsLogged(block: Int) = logs[block]?.size ?: 0
    fun measuredIn(block: Int, round: Int): Map<Int, String> = measuredLogs[block]?.get(round).orEmpty()

    /** An item typed in by hand is not measured any more. */
    fun unmeasure(block: Int, round: Int, item: Int): SessionRun =
        copy(measuredLogs = measuredLogs + (block to (measuredLogs[block].orEmpty() + (round to (measuredIn(block, round) - item)))))

    fun blockStarted(block: Int) = blockStartedAt.containsKey(block)
}

/** One exercise of one round, counted by the phone. [from] and [to]: app-clock time of the first and the last rep. */
@Serializable
data class PhoneCount(/** A SensorMode name. */ val mode: String, val value: Int, val from: Long, val to: Long, /** The usual time of a rep. */ val repMs: Long? = null)

/** What became of a count once the athlete had looked at it: [kept] is the number they saved. */
@Serializable
data class CountCheck(val exerciseId: String, val mode: String, val counted: Int, val kept: Int, val atMillis: Long, val repMs: Long? = null)

/** The workout under way, kept on disk: phones short of memory close the app within seconds of leaving it. */
@Serializable
data class OpenSession(val circuit: Circuit, val run: SessionRun, val rpe: Int? = null) {
    /**
     * Whether to go on with it at [now]. Not after [KEEP_MS], and not when the athlete's last workout was saved
     * after this one began: the app was then closed between saving the result and clearing this file.
     */
    fun resumable(now: Long, lastWorkoutAt: Long?): Boolean =
        now - run.startedAt in 0..KEEP_MS && (lastWorkoutAt == null || lastWorkoutAt < run.startedAt) && run.block in circuit.blocks.indices

    companion object {
        const val KEEP_MS = 6 * 3_600_000L
    }
}
