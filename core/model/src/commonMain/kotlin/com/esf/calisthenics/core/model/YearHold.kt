package com.esf.calisthenics.core.model

import kotlinx.serialization.Serializable

/** Ten seconds of one hold a day, for a year (see YearHolds). Every hold the athlete ever chose keeps its own days. */
@Serializable
data class YearHold(
    /** The exercise id of the hold they do now. */
    val current: String,
    val runs: List<HoldRun> = emptyList(),
    /** The try being timed, or timed and not confirmed yet. Written down from its first second: Android may close the app. */
    val waiting: HoldTry? = null,
    /** The last day that gave XP, so that changing the hold can't give it twice. */
    val lastXpDay: Long? = null,
)

/** The days of one hold, oldest first. */
@Serializable
data class HoldRun(val exercise: String, val days: List<HoldDay> = emptyList())

/** One epoch day and its tries, in tenths of a second. */
@Serializable
data class HoldDay(val day: Long, val tries: List<Int> = emptyList())

/** [stopped] false: the clock was still running when this was written, so [tenths] is only the last time it saw. */
@Serializable
data class HoldTry(val day: Long, val tenths: Int = 0, val stopped: Boolean = false)
