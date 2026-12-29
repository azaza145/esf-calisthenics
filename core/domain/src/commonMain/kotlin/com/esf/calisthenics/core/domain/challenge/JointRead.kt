package com.esf.calisthenics.core.domain.challenge

import com.esf.calisthenics.core.model.SetJoints
import kotlin.math.abs
import kotlin.math.roundToInt

/** The joints whose angle one camera can read. */
enum class Joint(val words: String) { ELBOW("elbow"), KNEE("knee"), HIP("hip") }

/**
 * The angles of one picture, left and right apart. They are angles in the picture, not in the room: right only when the limb
 * moves in the plane of the picture. [JointRead] decides when that is good enough to be said.
 */
internal class Joints(lm: List<Landmark>, unit: Double) {
    /** For each [Joint]: left, right. Null when one of its three points isn't well seen. */
    val angles: List<List<Double?>> = Joint.entries.map { j ->
        PoseMath.Side.entries.map { s ->
            val p = when (j) {
                Joint.ELBOW -> listOf(s.shoulder, s.elbow, s.wrist)
                Joint.KNEE -> listOf(s.hip, s.knee, s.ankle)
                Joint.HIP -> listOf(s.shoulder, s.hip, s.knee)
            }.map { lm[it] }
            if (p.any { it.visibility < CLEAR }) null else PoseMath.angle(p[0], p[1], p[2])
        }
    }
    private val bothShoulders = lm[PoseIndex.L_SHOULDER].visibility >= CLEAR && lm[PoseIndex.R_SHOULDER].visibility >= CLEAR
    private val bothHips = lm[PoseIndex.L_HIP].visibility >= CLEAR && lm[PoseIndex.R_HIP].visibility >= CLEAR
    /** How wide the shoulders look, in body lengths: near 0 from the side, about 0.25 from the front. */
    val width: Double = abs(lm[PoseIndex.L_SHOULDER].x - lm[PoseIndex.R_SHOULDER].x) / unit
    /** How much lower the left shoulder and the left hip are, in body lengths. */
    val shoulders: Double? = if (bothShoulders) (lm[PoseIndex.L_SHOULDER].y - lm[PoseIndex.R_SHOULDER].y) / unit else null
    val hips: Double? = if (bothHips) (lm[PoseIndex.L_HIP].y - lm[PoseIndex.R_HIP].y) / unit else null
    /** The higher knee: 0 left, 1 right. In a lunge that is the leg in front. */
    val lead: Int = if (lm[PoseIndex.L_KNEE].y < lm[PoseIndex.R_KNEE].y) 0 else 1
    val stands: Int = if (lm[PoseIndex.L_ANKLE].y > lm[PoseIndex.R_ANKLE].y) 0 else 1

    private companion object { const val CLEAR = 0.6 }
}

/** What the joints did in one rep. */
class RepJoints internal constructor(during: List<FlowFrame>) {
    /** The view: see [Joints.width]. */
    val width: Double = during.map { it.joints.width }.sorted()[during.size / 2]
    /** The most bent and the straightest, for left and right. The very last value at each end is left out: it can be a glitch. */
    val bent: List<List<Double?>>
    val straight: List<List<Double?>>
    init {
        val all = Joint.entries.map { j ->
            (0..1).map { side -> during.mapNotNull { it.joints.angles[j.ordinal][side] }.takeIf { it.size >= 0.8 * during.size && it.size >= 5 }?.sorted() }
        }
        bent = all.map { j -> j.map { it?.get(1) } }
        straight = all.map { j -> j.map { it?.get(it.size - 2) } }
    }
    /** How much further the left side went down than the right one. A phone that leans changes both ends of the rep, so it drops out. */
    val shoulders: Double?
    val hips: Double?
    val lead: Int
    /** The foot lower in the picture: the leg that stands in a pistol squat. */
    val stands: Int
    init {
        val low = during.maxBy { it.shoulder.y }.joints
        val high = during.minBy { it.shoulder.y }.joints
        shoulders = low.shoulders?.let { a -> high.shoulders?.let { a - it } }
        hips = low.hips?.let { a -> high.hips?.let { a - it } }
        lead = low.lead
        stands = low.stands
    }
}

/**
 * What may be said about angles and about left and right, from one camera.
 *
 * Measured against laboratory cameras, a single camera is 15 to 30 degrees off (docs/FREE_FLOW.md), so an angle is always
 * "about", in steps of ten, and only a large fault is called one. Inside one set the same camera makes the same mistake every
 * time: on filmed sets of real people the reps stayed within 2 to 5 degrees of each other.
 */
object JointRead {
    const val SIDE = "SIDE"; const val FRONT = "FRONT"; const val BETWEEN = "BETWEEN"
    /** Shoulders this narrow: at most about 20 degrees away from a pure side view. This wide: at most about 30 from the front. */
    private const val NARROW = 0.09
    private const val WIDE = 0.21
    /** Both limbs seen from the side should agree. When they don't, the hidden one is a guess of the model. */
    private const val AGREE = 20.0
    /** Of the body. Filmed squats of real people stayed under 0.02. */
    private const val LEAN = 40
    private const val LEG_DEGREES = 15
    private const val ENOUGH = 6
    private const val UNEVEN = 4

    /** The joint worth reading, and from where it can be read. */
    private fun main(m: FlowMove): Pair<Joint, String>? = when (m) {
        FlowMove.SQUAT, FlowMove.PISTOL, FlowMove.LUNGE -> Joint.KNEE to SIDE
        FlowMove.PUSH_UP, FlowMove.DIP, FlowMove.BENCH_DIP, FlowMove.HANDSTAND_PUSH_UP, FlowMove.ROW -> Joint.ELBOW to SIDE
        FlowMove.PULL_UP, FlowMove.CHIN_UP -> Joint.ELBOW to FRONT
        FlowMove.SIT_UP, FlowMove.KNEE_RAISE, FlowMove.LEG_RAISE, FlowMove.GLUTE_BRIDGE -> Joint.HIP to SIDE
        else -> null
    }
    /** Upright and the same on both sides. In a push-up seen from the head the near shoulder always looks lower. */
    private val EVEN = setOf(FlowMove.SQUAT, FlowMove.PULL_UP, FlowMove.CHIN_UP, FlowMove.DIP)
    private val ONE_LEG = setOf(FlowMove.LUNGE, FlowMove.PISTOL)

    private fun view(width: Double) = if (width <= NARROW) SIDE else if (width >= WIDE) FRONT else BETWEEN

    /** The most bent and the straightest angle of one rep, by the same rules as [of]. Null when the view doesn't allow it. */
    fun rep(m: FlowMove, r: RepJoints): Pair<Double?, Double?>? {
        val (joint, from) = main(m) ?: return null
        if (view(r.width) != from) return null
        fun one(sides: List<Double?>): Double? {
            if (m in ONE_LEG) return sides[if (m == FlowMove.PISTOL) r.stands else r.lead]
            val (a, b) = sides
            return if (a == null || b == null) a ?: b else if (abs(a - b) <= AGREE) (a + b) / 2 else null
        }
        return one(r.bent[joint.ordinal]) to one(r.straight[joint.ordinal])
    }

    /** How much further one shoulder went in this rep, or null when the view or the movement says nothing about it. */
    fun leaned(m: FlowMove, r: RepJoints): Double? = if (m in EVEN && view(r.width) == FRONT) r.shoulders else null
    fun comparesSides(m: FlowMove) = m in EVEN
    fun locks(m: FlowMove) = m in LOCK

    fun of(s: FlowSet): SetJoints? {
        val reps = s.reps.mapNotNull { it.joints }
        if (reps.isEmpty() || reps.size != s.reps.size) return null
        val width = reps.map { it.width }.sorted()[reps.size / 2]
        val view = view(width)
        // From the front, the higher knee isn't surely the one in front.
        val legs = if (s.move in ONE_LEG && view != FRONT) reps.map { if (s.move == FlowMove.PISTOL) it.stands else it.lead } else emptyList()
        val (joint, from) = main(s.move) ?: (null to null)
        fun one(sides: List<Double?>, rep: Int): Double? {
            if (s.move in ONE_LEG && legs.isEmpty()) return null
            if (legs.isNotEmpty()) return sides[legs[rep]]
            val (l, r) = sides
            if (l == null || r == null) return l ?: r
            return if (abs(l - r) <= AGREE) (l + r) / 2 else null
        }
        val read = joint != null && view == from
        val bent = if (read) reps.mapIndexedNotNull { i, r -> one(r.bent[joint!!.ordinal], i)?.roundToInt() } else emptyList()
        val straight = if (read) reps.mapIndexedNotNull { i, r -> one(r.straight[joint!!.ordinal], i)?.roundToInt() } else emptyList()
        val whole = bent.size == reps.size && straight.size == reps.size
        val lean = if (view == FRONT && s.move in EVEN) reps.mapNotNull { r -> r.shoulders?.let { (it * 1000).roundToInt() } }.takeIf { it.size == reps.size }.orEmpty() else emptyList()
        return SetJoints(view, joint?.name, if (whole) bent else emptyList(), if (whole) straight else emptyList(), lean, legs)
    }

    private fun List<Int>.middle() = sorted()[size / 2]
    /** To the nearest ten: more would be a precision that one camera doesn't have. */
    fun about(degrees: Int): Int = (degrees / 10.0).roundToInt() * 10

    /** "Knee: from about 170° to about 80°." Null when the angles could not be read. */
    fun angles(j: SetJoints): String? {
        val joint = Joint.entries.firstOrNull { it.name == j.joint } ?: return null
        if (j.bent.size < 2 || j.straight.size < 2) return null
        return "${joint.words.replaceFirstChar { it.uppercase() }}: from about ${about(j.straight.middle())}° to about ${about(j.bent.middle())}°"
    }

    /** Where to put the phone to get more. Null when nothing is missing. */
    fun place(m: FlowMove, j: SetJoints): String? {
        val (joint, from) = main(m) ?: return null
        if (j.bent.isNotEmpty()) return null
        val where = if (from == SIDE) "straight from the side" else "straight from the front"
        return if (j.view == from) "The ${joint.words} was hidden in some reps, so its angle is not shown." else "To read the angle of your ${joint.words}, put the phone $where."
    }

    /** Left and right, and faults large enough to be more than a mistake of the camera. */
    fun notes(m: FlowMove, j: SetJoints): List<FlowForm.Note> {
        val out = mutableListOf<FlowForm.Note>()
        if (j.legs.isNotEmpty()) {
            val left = j.legs.count { it == 0 }; val right = j.legs.size - left
            when {
                // One leg a set is a choice, and one leg mistaken for the other makes a difference of two.
                minOf(left, right) > 0 && abs(left - right) >= UNEVEN -> out += FlowForm.Note(false, "The camera saw $left reps on the left leg and $right on the right. Give both the same.")
                j.bent.size == j.legs.size && minOf(left, right) >= 3 -> {
                    val (l, r) = (0..1).map { side -> j.bent.filterIndexed { i, _ -> j.legs[i] == side }.middle() }
                    if (abs(l - r) >= LEG_DEGREES) out += FlowForm.Note(false, "You went less deep on the ${if (l > r) "left" else "right"} leg: the knee bent about ${about(abs(l - r))}° less. Begin the next set with that leg.")
                    else out += FlowForm.Note(true, "Left and right leg went about as deep.")
                }
            }
        }
        if (j.lean.size >= ENOUGH) {
            val lean = j.lean.middle()
            val same = j.lean.count { it * lean > 0 && abs(it) > LEAN / 2 }
            if (abs(lean) > LEAN && same >= 0.8 * j.lean.size) out += FlowForm.Note(false, "Your ${if (lean > 0) "left" else "right"} shoulder went further than the other one in $same of ${j.lean.size} reps. Slow down and move both sides together.")
            else if (abs(lean) <= LEAN / 2) out += FlowForm.Note(true, "Both shoulders moved together.")
        }
        // How deep a rep has to be is the rule of the counter: a half one isn't counted.
        if (j.straight.size >= 4) {
            val straight = j.straight.middle()
            if (m in LOCK && straight < 135) out += FlowForm.Note(false, "Your arms stayed bent at the end of the reps, at about ${about(straight)}°. Straighten them.")
        }
        return out
    }
    private val LOCK = setOf(FlowMove.PUSH_UP, FlowMove.DIP, FlowMove.PULL_UP, FlowMove.CHIN_UP)
}
