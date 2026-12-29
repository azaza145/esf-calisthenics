package com.esf.calisthenics.core.domain.challenge

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.sqrt

/** One body landmark in normalised image coordinates (x right, y down, 0..1), as MediaPipe Pose gives it. */
data class Landmark(val x: Double, val y: Double, val visibility: Double = 1.0)

/** BlazePose / MediaPipe Pose Landmarker indices (33 points). */
object PoseIndex {
    const val NOSE = 0
    const val L_SHOULDER = 11; const val R_SHOULDER = 12
    const val L_ELBOW = 13; const val R_ELBOW = 14
    const val L_WRIST = 15; const val R_WRIST = 16
    const val L_HIP = 23; const val R_HIP = 24
    const val L_KNEE = 25; const val R_KNEE = 26
    const val L_ANKLE = 27; const val R_ANKLE = 28
    const val COUNT = 33
    val BODY = listOf(NOSE, L_SHOULDER, R_SHOULDER, L_ELBOW, R_ELBOW, L_WRIST, R_WRIST, L_HIP, R_HIP, L_KNEE, R_KNEE, L_ANKLE, R_ANKLE)
}

/**
 * One-Euro filter (Casiez et al. 2012): heavy smoothing when a point is still, little lag when it moves fast.
 * Removes landmark jitter so single noisy frames don't count or break reps.
 */
class OneEuroFilter(private val minCutoff: Double = 1.2, private val beta: Double = 0.02, private val dCutoff: Double = 1.0) {
    private var x: Double? = null
    private var dx = 0.0
    private var lastT: Long? = null

    private fun alpha(cutoff: Double, dt: Double): Double {
        val tau = 1.0 / (2 * PI * cutoff)
        return 1.0 / (1.0 + tau / dt)
    }

    fun filter(value: Double, tMs: Long): Double {
        val prev = x
        val pt = lastT
        lastT = tMs
        if (prev == null || pt == null) { x = value; return value }
        val dt = ((tMs - pt).coerceAtLeast(1)) / 1000.0
        val rawDx = (value - prev) / dt
        dx += alpha(dCutoff, dt) * (rawDx - dx)
        val cutoff = minCutoff + beta * abs(dx)
        val out = prev + alpha(cutoff, dt) * (value - prev)
        x = out
        return out
    }
}

/** Filters all 33 landmarks frame by frame. */
class PoseSmoother {
    private val fx = List(PoseIndex.COUNT) { OneEuroFilter() }
    private val fy = List(PoseIndex.COUNT) { OneEuroFilter() }
    fun smooth(lm: List<Landmark>, tMs: Long): List<Landmark> =
        lm.mapIndexed { i, l -> if (i < PoseIndex.COUNT) Landmark(fx[i].filter(l.x, tMs), fy[i].filter(l.y, tMs), l.visibility) else l }
}

object PoseMath {
    /** Angle ABC in degrees (at B). */
    fun angle(a: Landmark, b: Landmark, c: Landmark): Double {
        val v1x = a.x - b.x; val v1y = a.y - b.y; val v2x = c.x - b.x; val v2y = c.y - b.y
        val n = sqrt(v1x * v1x + v1y * v1y) * sqrt(v2x * v2x + v2y * v2y)
        if (n < 1e-9) return 180.0
        return acos(((v1x * v2x + v1y * v2y) / n).coerceIn(-1.0, 1.0)) * 180.0 / kotlin.math.PI
    }

    /**
     * The model gives both x and y from 0 to 1, whatever the shape of the picture. Angles are only right when both use the
     * same unit, so x is scaled by [widthToHeight] of the picture: 0.75 for an upright phone, 1.33 for one on its side.
     */
    fun inProportion(lm: List<Landmark>, widthToHeight: Double): List<Landmark> = lm.map { it.copy(x = it.x * widthToHeight) }

    /** Angle of the line a→b from horizontal, 0..90 degrees. */
    fun fromHorizontal(a: Landmark, b: Landmark): Double {
        val deg = abs(atan2(b.y - a.y, b.x - a.x) * 180.0 / kotlin.math.PI)
        return if (deg > 90) 180 - deg else deg
    }

    /** Uses the side of the body the camera sees better. */
    fun side(lm: List<Landmark>): Side {
        val l = listOf(PoseIndex.L_SHOULDER, PoseIndex.L_ELBOW, PoseIndex.L_HIP, PoseIndex.L_KNEE, PoseIndex.L_ANKLE).sumOf { lm[it].visibility }
        val r = listOf(PoseIndex.R_SHOULDER, PoseIndex.R_ELBOW, PoseIndex.R_HIP, PoseIndex.R_KNEE, PoseIndex.R_ANKLE).sumOf { lm[it].visibility }
        return if (l >= r) Side.LEFT else Side.RIGHT
    }

    enum class Side(val shoulder: Int, val elbow: Int, val wrist: Int, val hip: Int, val knee: Int, val ankle: Int) {
        LEFT(PoseIndex.L_SHOULDER, PoseIndex.L_ELBOW, PoseIndex.L_WRIST, PoseIndex.L_HIP, PoseIndex.L_KNEE, PoseIndex.L_ANKLE),
        RIGHT(PoseIndex.R_SHOULDER, PoseIndex.R_ELBOW, PoseIndex.R_WRIST, PoseIndex.R_HIP, PoseIndex.R_KNEE, PoseIndex.R_ANKLE),
    }

    /** Framing check before the countdown: every body landmark visible and inside the picture. */
    fun framing(lm: List<Landmark>?, minVisibility: Double = 0.5, margin: Double = 0.02): FramingResult {
        if (lm == null || lm.size < PoseIndex.COUNT) return FramingResult(false, "No one in view: step back into the frame")
        val missing = PoseIndex.BODY.filter { lm[it].visibility < minVisibility }
        if (missing.isNotEmpty()) return FramingResult(false, "Whole body must be visible: ${if (missing.any { it >= PoseIndex.L_KNEE }) "feet" else "arms"} not seen")
        val out = PoseIndex.BODY.any { lm[it].x !in margin..(1 - margin) || lm[it].y !in margin..(1 - margin) }
        return if (out) FramingResult(false, "Step back: part of your body is at the edge") else FramingResult(true, "Framing OK")
    }
}

data class FramingResult(val ok: Boolean, val message: String)

/** Movements the camera mode can judge. */
enum class PoseExercise {
    PUSH_UP, PULL_UP, DIP, SQUAT, PLANK, L_SIT, HORIZONTAL_HOLD, HOLLOW,
    /** No rules for it: only counted, by [PoseRhythmCounter]. */
    ANY,
}

/**
 * Per-exercise rep state machine on smoothed landmarks: TOP → DESCENDING → BOTTOM → ASCENDING → TOP (rep).
 * Feedback is given once per rep, at its end, never per frame.
 *
 * Thresholds:
 *  - push-up: bottom when elbow < 90°, top when elbow > 160°; shoulder–hip–ankle within 15° of straight (≥ 165°).
 *  - dip: bottom when elbow < 90°, top when elbow > 160°.
 *  - pull-up: top when the nose is above the wrists, bottom (rep done) when elbows > 160°.
 *  - squat / pistol: bottom when the hip is below the knee, top when the knee > 160°.
 */
class PoseRepCounter(private val exercise: PoseExercise) {
    enum class Phase { TOP, DESCENDING, BOTTOM, ASCENDING }

    var phase = Phase.TOP; private set
    private var started = false
    private var faultThisRep: String? = null
    private var breaks = 0
    val events = mutableListOf<RepEvent>()
    val reps: Int get() = events.count { it.counted }
    val stopped: Boolean get() = breaks >= ChallengeRules.FORM_BREAK_LIMIT

    fun feed(lm: List<Landmark>, t: Long): RepEvent? {
        if (stopped) return null
        val s = PoseMath.side(lm)
        val elbow = PoseMath.angle(lm[s.shoulder], lm[s.elbow], lm[s.wrist])
        val knee = PoseMath.angle(lm[s.hip], lm[s.knee], lm[s.ankle])
        val line = PoseMath.angle(lm[s.shoulder], lm[s.hip], lm[s.ankle])
        val (atTop, atBottom) = when (exercise) {
            PoseExercise.PUSH_UP, PoseExercise.DIP -> (elbow > 160) to (elbow < 90)
            PoseExercise.PULL_UP -> (elbow > 160) to (lm[PoseIndex.NOSE].y < minOf(lm[PoseIndex.L_WRIST].y, lm[PoseIndex.R_WRIST].y))
            PoseExercise.SQUAT -> (knee > 160) to (lm[s.hip].y > lm[s.knee].y)
            else -> return null
        }
        if (exercise == PoseExercise.PUSH_UP && line < 165 && phase != Phase.TOP) faultThisRep = "Hips sagging or piking"

        // Reps start from the top (straight arms / standing / dead hang).
        if (!started) { if (atTop) started = true; return null }
        when (phase) {
            Phase.TOP -> if (!atTop) phase = Phase.DESCENDING
            Phase.DESCENDING -> when {
                atBottom -> phase = Phase.BOTTOM
                atTop -> { phase = Phase.TOP; return finish(t, "Short range: didn't reach the bottom") }
            }
            Phase.BOTTOM -> if (!atBottom) phase = Phase.ASCENDING
            Phase.ASCENDING -> when {
                atTop -> { phase = Phase.TOP; return finish(t, faultThisRep) }
                atBottom -> phase = Phase.BOTTOM
            }
        }
        return null
    }

    private fun finish(t: Long, fault: String?): RepEvent {
        faultThisRep = null
        val ev = RepEvent(t, if (fault == null) BeatGrade.GOOD else BeatGrade.MISS, fault == null, fault)
        if (fault == null) breaks = 0 else breaks++
        return ev.also { events += it }
    }
}

/**
 * Camera holds: the clock advances only while the body-line angles are in the window.
 *  - plank: shoulder–hip–ankle ≥ 165°.
 *  - L-sit: hip angle (shoulder–hip–ankle) 90° ± 15°, knees > 160°.
 *  - front lever / planche (horizontal hold): shoulder→ankle within 15° of horizontal.
 *  - hollow: shoulder–hip–ankle 145–175° and ankles off the floor line (above the hips).
 */
class PoseHoldTimer(private val exercise: PoseExercise, private val graceMs: Long = 1000) {
    var heldMs = 0L; private set
    var inside = false; private set
    var breaks = 0; private set
    private var lastT: Long? = null
    private var outSince: Long? = null
    private var counted = false
    val stopped: Boolean get() = breaks >= ChallengeRules.FORM_BREAK_LIMIT

    fun inWindow(lm: List<Landmark>): Boolean {
        val s = PoseMath.side(lm)
        val line = PoseMath.angle(lm[s.shoulder], lm[s.hip], lm[s.ankle])
        val knee = PoseMath.angle(lm[s.hip], lm[s.knee], lm[s.ankle])
        return when (exercise) {
            PoseExercise.PLANK -> line >= 165
            PoseExercise.L_SIT -> abs(line - 90) <= 15 && knee > 160
            PoseExercise.HORIZONTAL_HOLD -> PoseMath.fromHorizontal(lm[s.shoulder], lm[s.ankle]) <= 15 && line >= 160
            PoseExercise.HOLLOW -> line in 145.0..175.0 && lm[s.ankle].y < lm[s.hip].y
            else -> false
        }
    }

    fun feed(lm: List<Landmark>, t: Long) {
        val prev = lastT
        lastT = t
        if (stopped) return
        inside = inWindow(lm)
        if (inside) {
            if (prev != null) heldMs += t - prev
            outSince = null; counted = false
        } else {
            val since = outSince ?: t.also { outSince = it }
            if (!counted && t - since > graceMs) { breaks++; counted = true }
        }
    }
}
