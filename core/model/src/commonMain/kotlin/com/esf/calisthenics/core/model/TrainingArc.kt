package com.esf.calisthenics.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class ArcKind { TEST, RECORD, SKILL }

/**
 * One goal and one day to try it, some weeks away (see TrainingArcs). Days are epoch days. Kept on the phone.
 * [ref]: the name of an assessment test, or the id of a world record or a skill.
 */
@Serializable
data class TrainingArc(
    val kind: ArcKind,
    val ref: String,
    /** The best so far on the day it began. 0: never done. */
    val start: Int,
    val target: Int,
    val startDay: Long,
    /** The day as chosen on [setOn]. A pause after that moves it: read it with TrainingArcs.day. */
    val day: Long,
    val setOn: Long = startDay,
    /** Trainings a week, for an athlete who has not chosen their training days. */
    val perWeek: Int = 3,
    /** For a skill: the exercise of the step it aims at, and the weight that step asks for. */
    val move: String? = null,
    val loadKg: Double = 0.0,
    /** Why it matters, in the athlete's own words. Never on a shared picture. */
    val why: String = "",
    /** Null on a closed arc: the athlete kept no number. */
    val result: Int? = null,
    /** The day it was closed. Null: under way. */
    val closedOn: Long? = null,
    /** Training days in it, counted when it was closed. */
    val trainings: Int = 0,
)
