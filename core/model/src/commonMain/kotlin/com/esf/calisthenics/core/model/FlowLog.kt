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
    val joints: SetJoints? = null,
)

/** The joints in one set, as far as the view of the camera allows. Angles are degrees in the picture; an empty list means they were not read. */
@Serializable
data class SetJoints(
    /** "SIDE", "FRONT", or "BETWEEN" when neither is seen well. */
    val view: String,
    /** The joint that says most about this movement: "ELBOW", "KNEE" or "HIP". */
    val joint: String? = null,
    /** Its smallest and its largest angle in each rep. */
    val bent: List<Int> = emptyList(),
    val straight: List<Int> = emptyList(),
    /** From the front: how much further the left shoulder went than the right one in each rep, in thousandths of the body. */
    val lean: List<Int> = emptyList(),
    /** Lunges and pistol squats: the leg that worked in each rep, 0 left, 1 right. */
    val legs: List<Int> = emptyList(),
)

/** One set of a saved Free Flow training. [atMillis] is the same for all sets of the training. */
@Serializable
data class FlowLog(val atMillis: Long, /** A FlowMove name. */ val move: String, val count: Int, val seconds: Int, val form: SetForm? = null)
