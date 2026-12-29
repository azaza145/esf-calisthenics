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
    /** The mark of each rep in tenths, 0 to 100 (see RepJudge). Empty: not judged. */
    val notes: List<Int> = emptyList(),
    /** What the marks lost over the whole set, in tenths, by the name of the fault. */
    val lost: Map<String, Int> = emptyMap(),
    /** What was measured in each rep and what it cost, one short text a rep: see RepWhy, which writes and reads them. */
    val why: List<String> = emptyList(),
    /** Faults that could not be looked for, because of where the phone stood. */
    val unseen: List<String> = emptyList(),
    /** How fast the body was lifted in each rep, in thousandths of its length a second. */
    val lift: List<Int> = emptyList(),
    val print: SetPrint? = null,
)

/**
 * The movement of a set as it was, small enough to keep: see MovementPrint, which writes and reads the texts.
 * Only lines and angles of the body, never a picture.
 */
@Serializable
data class SetPrint(
    /** The reps kept, counted from 1. */
    val reps: List<Int>,
    /** The angles of every kept rep, all the way round. */
    val rings: String,
    /** The way of the shoulders in every kept rep. */
    val trail: String,
    /** The whole body in the rep with the best mark, and in the one with the lowest. */
    val best: String, val bestRep: Int,
    val weak: String? = null, val weakRep: Int? = null,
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
