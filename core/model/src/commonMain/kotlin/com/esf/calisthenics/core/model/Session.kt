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
    val restUntil: Long? = null,
    /** Set when the session moves to review: the total stopwatch stops here. */
    val endedAt: Long? = null,
) {
    fun roundsLogged(block: Int) = logs[block]?.size ?: 0
    fun blockStarted(block: Int) = blockStartedAt.containsKey(block)
}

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
