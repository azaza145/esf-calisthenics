package com.esf.calisthenics.core.domain.challenge

import kotlin.math.abs
import kotlin.math.roundToInt

/** What is drawn over the picture while the athlete moves: every angle, the trail, the speed. It never counts or marks anything. */
class LiveTrace(/** Metres in one body length, when the height is known: see [RepJudge.metres]. */ private val metres: Double? = null) {
    /** An angle to write at the point [index] of the body, in steps of five so that the number can be read. */
    class Angle(val index: Int, val degrees: Int)
    enum class Phase(val title: String) { UP("Up"), DOWN("Down"), STILL("Still") }
    class View(
        val angles: List<Angle> = emptyList(),
        /** Where the shoulders were in the last seconds, the oldest first, in parts of the picture. */ val trail: List<Pair<Double, Double>> = emptyList(),
        val phase: Phase = Phase.STILL,
        /** Metres a second, or null without a height. */ val speed: Double? = null,
        /** Speed next to a brisk pull, 0 to 1. */ val pace: Double = 0.0,
    )

    private class Spot(val t: Long, val x: Double, val y: Double)
    private val trail = ArrayDeque<Spot>()
    private var unit = 0.0

    /** [lm]: the smoothed body in parts of the picture, [shape] the width of the picture divided by its height. */
    fun feed(lm: List<Landmark>?, t: Long, shape: Double): View {
        while (trail.isNotEmpty() && (t - trail.first().t > TRAIL_MS || t < trail.first().t)) trail.removeFirst()
        if (lm == null) return View(trail = trail.map { it.x to it.y })
        val real = PoseMath.inProportion(lm, shape)
        unit = maxOf(unit * 0.999, FlowFrame.length(real))
        val l = lm[PoseIndex.L_SHOULDER]; val r = lm[PoseIndex.R_SHOULDER]
        if (maxOf(l.visibility, r.visibility) > FlowFrame.SEEN) trail.addLast(Spot(t, (l.x + r.x) / 2, (l.y + r.y) / 2))
        val now = trail.lastOrNull()
        val was = trail.lastOrNull { t - it.t >= SPEED_MS }
        val v = if (now == null || was == null || unit < 1e-6 || t - was.t > 3 * SPEED_MS) 0.0 else (was.y - now.y) / unit / ((now.t - was.t).coerceAtLeast(1) / 1000.0)
        return View(
            JOINTS.mapNotNull { (a, b, c) -> if (listOf(a, b, c).all { real[it].visibility > CLEAR }) Angle(b, (PoseMath.angle(real[a], real[b], real[c]) / 5).roundToInt() * 5) else null },
            trail.map { it.x to it.y },
            if (abs(v) < SLOW) Phase.STILL else if (v > 0) Phase.UP else Phase.DOWN,
            metres?.let { abs(v) * it }, (abs(v) / BRISK).coerceIn(0.0, 1.0),
        )
    }

    companion object {
        private const val TRAIL_MS = 3_500L
        private const val SPEED_MS = 120L
        private const val CLEAR = 0.5
        /** Body lengths a second. */
        private const val SLOW = 0.08
        private const val BRISK = 0.9
        private val JOINTS = PoseMath.Side.entries.flatMap { s ->
            listOf(Triple(s.shoulder, s.elbow, s.wrist), Triple(s.elbow, s.shoulder, s.hip), Triple(s.shoulder, s.hip, s.knee), Triple(s.hip, s.knee, s.ankle))
        }
    }
}
