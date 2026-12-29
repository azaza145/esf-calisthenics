package com.esf.calisthenics.core.domain.challenge

import com.esf.calisthenics.core.model.SetPrint
import kotlin.math.abs
import kotlin.math.roundToInt

/** How long the body took down and up, each measured on a clean part of the way and stretched to the whole of it. */
class RepTempo(val downMs: Double, val upMs: Double) {
    internal companion object {
        /** [way]: time and signal from the start of the rep until it is counted, on the way back. */
        fun of(way: List<Pair<Long, Double>>, range: Double, lowersFirst: Boolean): RepTempo? {
            val peak = way.indices.maxByOrNull { way[it].second } ?: return null
            val low = way[peak].second - range
            /** When the signal passes [share] of the way between two pictures. */
            fun cross(a: Pair<Long, Double>, b: Pair<Long, Double>, at: Double) = if (b.second == a.second) b.first.toDouble() else a.first + (b.first - a.first) * ((at - a.second) / (b.second - a.second)).coerceIn(0.0, 1.0)
            fun going(share: Double): Double? { val at = low + share * range; val i = (1..peak).lastOrNull { way[it - 1].second < at && way[it].second >= at } ?: return null; return cross(way[i - 1], way[i], at) }
            fun back(share: Double): Double? { val at = low + share * range; val i = (peak + 1..way.lastIndex).firstOrNull { way[it].second <= at } ?: return null; return cross(way[i - 1], way[i], at) }
            val there = ((going(0.85) ?: return null) - (going(0.2) ?: return null)) / 0.65
            val home = ((back(0.45) ?: return null) - (back(0.85) ?: return null)) / 0.4
            if (there < 50 || home < 50) return null
            return if (lowersFirst) RepTempo(there, home) else RepTempo(home, there)
        }
    }
}

/** The body in one rep: [MovementPrint.STEPS] positions, evenly spaced in time. Points as in [PoseIndex.BODY], in body lengths. */
class RepTrace internal constructor(val poses: List<List<Pair<Double, Double>>>, /** Up to the start of the next rep. */ val whole: Boolean) {
    internal companion object {
        fun of(frames: List<FlowFrame>, whole: Boolean = false): RepTrace? {
            if (frames.size < 4) return null
            val from = frames.first().t; val to = frames.last().t
            var k = 0
            return RepTrace(List(MovementPrint.STEPS) { s ->
                val t = from + (to - from) * s.toDouble() / (MovementPrint.STEPS - 1)
                while (k < frames.size - 2 && frames[k + 1].t < t) k++
                val a = frames[k]; val b = frames[k + 1]
                val w = ((t - a.t) / (b.t - a.t).coerceAtLeast(1)).coerceIn(0.0, 1.0)
                a.points.indices.map { i -> (a.points[i].x * (1 - w) + b.points[i].x * w) / a.unit to (a.points[i].y * (1 - w) + b.points[i].y * w) / a.unit }
            }, whole)
        }
    }
}

/**
 * The print a set leaves behind. Like a fingerprint it is made of lines that nobody drew: each rep goes once around, and its
 * distance from the middle is the angle of a joint. Beside it, the way of the shoulders and the body in the best and in the
 * lowest rep. Nothing in it is decoration; two sets never leave the same one.
 */
object MovementPrint {
    /** Positions in a rep. */
    const val STEPS = 16
    /** Reps kept. Of a longer set: evenly spread, always the first and the last. */
    const val MAX_REPS = 24
    /** The rings, from the inside out. */
    val RINGS = listOf("Knee", "Hip", "Shoulder", "Elbow")
    private const val POINTS = 13
    // Places in PoseIndex.BODY.
    const val SHOULDER = 1; const val ELBOW = 3; const val WRIST = 5; const val HIP = 7; const val KNEE = 9; const val ANKLE = 11
    /** Joint, and the two points it stands between. Left; right is one further. */
    private val JOINTS = listOf(Triple(HIP, KNEE, ANKLE), Triple(SHOULDER, HIP, KNEE), Triple(ELBOW, SHOULDER, HIP), Triple(SHOULDER, ELBOW, WRIST))
    /** What joins what, to draw the body. */
    val BONES = listOf(1 to 2, 1 to 3, 3 to 5, 2 to 4, 4 to 6, 1 to 7, 2 to 8, 7 to 8, 7 to 9, 9 to 11, 8 to 10, 10 to 12)

    private const val ABC = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
    private const val DEGREES = 3
    /** Body lengths that a place can be away from the middle. */
    private const val REACH = 4.0
    private fun StringBuilder.angle(deg: Double) { append(ABC[(deg / DEGREES).roundToInt().coerceIn(0, 60)]) }
    private fun StringBuilder.place(x: Double) { val n = ((x + REACH) / (2 * REACH) * 4095).roundToInt().coerceIn(0, 4095); append(ABC[n / 64]); append(ABC[n % 64]) }
    private fun String.digit(i: Int) = ABC.indexOf(this[i])
    private fun places(s: String): List<Double>? =
        if (s.length % 2 != 0 || s.any { it !in ABC }) null else List(s.length / 2) { (s.digit(2 * it) * 64 + s.digit(2 * it + 1)) / 4095.0 * 2 * REACH - REACH }

    /** The angle of joint [ring] (see [RINGS]) in [pose], left and right. */
    fun angles(pose: List<Pair<Double, Double>>, ring: Int): Pair<Double, Double> {
        val (a, b, c) = JOINTS[ring]
        fun at(i: Int) = Landmark(pose[i].first, pose[i].second)
        return PoseMath.angle(at(a), at(b), at(c)) to PoseMath.angle(at(a + 1), at(b + 1), at(c + 1))
    }

    /** Null when the reps left no trace, as in a hold. */
    fun of(s: FlowSet, marks: List<RepMark>): SetPrint? {
        val traces = s.reps.map { it.trace ?: return null }
        if (traces.size < 2 || marks.size != traces.size) return null
        val n = traces.size
        val kept = if (n <= MAX_REPS) (0 until n).toList() else (0 until MAX_REPS).map { it * (n - 1) / (MAX_REPS - 1) }
        val (ox, oy) = traces[0].poses[0].let { p -> (p[HIP].first + p[HIP + 1].first) / 2 to (p[HIP].second + p[HIP + 1].second) / 2 }
        fun body(i: Int) = buildString { traces[i].poses.forEach { pose -> pose.forEach { (x, y) -> place(x - ox); place(y - oy) } } }
        val best = marks.indices.maxBy { marks[it].note }
        val weak = marks.indices.minBy { marks[it].note }.takeIf { marks[best].note - marks[it].note >= RepJudge.WORTH_A_WORD }
        return SetPrint(
            kept.map { it + 1 },
            rings = buildString { kept.forEach { i -> RINGS.indices.forEach { ring -> traces[i].poses.forEach { pose -> angles(pose, ring).let { angle((it.first + it.second) / 2) } } } } },
            trail = buildString { kept.forEach { i -> traces[i].poses.forEach { p -> place((p[SHOULDER].first + p[SHOULDER + 1].first) / 2 - ox); place((p[SHOULDER].second + p[SHOULDER + 1].second) / 2 - oy) } } },
            best = body(best), bestRep = best + 1, weak = weak?.let(::body), weakRep = weak?.plus(1),
        )
    }

    /** For each kept rep and each ring: the angles all the way round. Null when the text isn't a print. */
    fun rings(p: SetPrint): List<List<List<Int>>>? {
        if (p.reps.isEmpty() || p.rings.length != p.reps.size * RINGS.size * STEPS || p.rings.any { it !in ABC }) return null
        return List(p.reps.size) { r -> List(RINGS.size) { k -> List(STEPS) { s -> p.rings.digit((r * RINGS.size + k) * STEPS + s) * DEGREES } } }
    }

    /** The way of the shoulders in each kept rep, in body lengths from where the hips began. y grows downward. */
    fun trail(p: SetPrint): List<List<Pair<Double, Double>>>? {
        val all = places(p.trail)?.chunked(2) { it[0] to it[1] } ?: return null
        return if (all.size == p.reps.size * STEPS) all.chunked(STEPS) else null
    }

    /** The positions of the body in [SetPrint.best] or [SetPrint.weak]. */
    fun body(text: String): List<List<Pair<Double, Double>>>? {
        val all = places(text)?.chunked(2) { it[0] to it[1] } ?: return null
        return if (all.size == STEPS * POINTS) all.chunked(POINTS) else null
    }

    /** How far the reps were from the usual one of the set, in degrees, over all joints and all the way round. */
    fun spread(p: SetPrint): Int? {
        val r = rings(p) ?: return null
        if (r.size < 3) return null
        var sum = 0.0
        for (k in RINGS.indices) for (s in 0 until STEPS) {
            val here = r.map { it[k][s] }.sorted()
            val middle = here[here.size / 2]
            sum += here.sumOf { abs(it - middle) } / here.size.toDouble()
        }
        return (sum / (RINGS.size * STEPS)).roundToInt()
    }

    /** A short name made of the lines themselves: the same print has the same one on every phone. */
    fun code(p: SetPrint): String {
        var h = 2166136261L
        (p.rings + p.trail).forEach { h = ((h xor it.code.toLong()) * 16777619L) and 0xFFFFFFFFL }
        return h.toString(16).uppercase().padStart(8, '0').let { it.take(4) + "-" + it.drop(4) }
    }
}
