package com.esf.calisthenics.core.model

import kotlinx.serialization.Serializable

/** What the camera measured of the reps of one set, in order. Lengths are thousandths of the athlete's own body. */
@Serializable
data class SetForm(
    /** How long each rep took. */
    val ms: List<Int>,
    /** How far the body went in each rep. */
    val depth: List<Int>,
    /** Reps that went only half of the way and were not counted. */
    val halves: Int = 0,
    /** Push-ups: how far the hips hung under the line from the shoulders to the feet. Less than 0: too high. */
    val sag: Int? = null,
)

/** One set of a saved Free Flow training. [atMillis] is the same for all sets of the training. */
@Serializable
data class FlowLog(val atMillis: Long, /** A FlowMove name. */ val move: String, val count: Int, val seconds: Int, val form: SetForm? = null)
