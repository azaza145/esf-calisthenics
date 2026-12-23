package com.esf.calisthenics.core.domain.challenge

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Grade of one rep against the beat. */
enum class BeatGrade(val title: String, val points: Int) { PERFECT("Perfect", 100), GOOD("Good", 60), MISS("Miss", 0) }

data class RepEvent(val atMs: Long, val grade: BeatGrade, val counted: Boolean, val fault: String? = null)

/**
 * Touch-to-Score: the phone lies under the athlete's face; its proximity sensor goes "near" at the bottom
 * of every push-up. Deterministic rules:
 *  - The beat starts at [startMs]. Rep k's bottom is due at start + down + k × period (2-1-1 → every 4 s).
 *  - A far → near transition is a rep attempt. Its distance to the nearest bottom beat grades it:
 *    ≤ [perfectMs] Perfect, ≤ [goodMs] Good, else Miss (bounced or rushed: no rep, form break).
 *  - Two attempts closer than [minRepMs] are one (sensor flicker).
 *  - Combo: Perfect/Good in a row. Score adds points × (1 + combo / 5).
 *  - [FORM_BREAK_LIMIT] misses in a row end the set.
 */
class ProximityBeatCounter(
    private val tempo: Tempo,
    private val startMs: Long,
    private val perfectMs: Long = 350,
    private val goodMs: Long = 800,
    private val minRepMs: Long = 1200,
) {
    private var near = false
    private var lastAttemptMs = Long.MIN_VALUE / 2
    val events = mutableListOf<RepEvent>()
    var combo = 0; private set
    var bestCombo = 0; private set
    var score = 0; private set
    var breaksInRow = 0; private set
    val reps: Int get() = events.count { it.counted }
    val stopped: Boolean get() = breaksInRow >= ChallengeRules.FORM_BREAK_LIMIT

    private val periodMs get() = (tempo.period * 1000).toLong()
    private val firstBottomMs get() = startMs + (tempo.down * 1000).toLong()

    /** Time of the bottom beat nearest to [t]. */
    fun nearestBeat(t: Long): Long {
        if (t <= firstBottomMs) return firstBottomMs
        val k = ((t - firstBottomMs).toDouble() / periodMs).roundToInt()
        return firstBottomMs + k * periodMs
    }

    /** Progress 0..1 through the current rep's beat cycle, for the falling-ring animation. */
    fun phase(t: Long): Double = (((t - startMs) % periodMs + periodMs) % periodMs).toDouble() / periodMs

    fun feed(isNear: Boolean, t: Long): RepEvent? {
        val was = near
        near = isNear
        if (stopped || !isNear || was || t - lastAttemptMs < minRepMs) return null
        lastAttemptMs = t
        val off = abs(t - nearestBeat(t))
        val grade = when {
            off <= perfectMs -> BeatGrade.PERFECT
            off <= goodMs -> BeatGrade.GOOD
            else -> BeatGrade.MISS
        }
        val counted = grade != BeatGrade.MISS
        if (counted) {
            combo++; bestCombo = maxOf(bestCombo, combo); breaksInRow = 0
            score += (grade.points * (1 + combo / 5.0)).roundToInt()
        } else {
            combo = 0; breaksInRow++
        }
        return RepEvent(t, grade, counted, if (counted) null else "Off the beat: bounced or rushed").also { events += it }
    }
}

/**
 * Pocket mode: phone in a pocket or armband, accelerometer at 50–100 Hz.
 *  1. Gravity is tracked with a slow low-pass filter; vertical acceleration = a·ĝ − |g|.
 *  2. Vertical acceleration is smoothed with a fast low-pass filter.
 *  3. Lobes: the signal above +[lobe] or below −[lobe] (m/s²). One rep (up then down, or down then up)
 *     is + − + lobes; a rep is counted when a + lobe ends after a − lobe.
 *  4. A rep is rejected (form break) if a lobe peaks above [kip] (kipping / jumping), the sideways
 *     acceleration exceeds [sway] (swinging), it lasted less than [minRepMs], or its estimated travel is
 *     under [minTravelM]. Travel comes from the − lobe: for a smooth (cosine) move, travel ≈ 2·peak·T²/π²,
 *     with T the time spent below −[lobe] (a slow half rep has a small, short − lobe).
 *  5. Smoothness 0..100 from the mean jerk of the rep.
 */
class PocketRepDetector(
    private val lobe: Double = 0.45,
    private val kip: Double = 7.0,
    private val sway: Double = 4.0,
    private val minRepMs: Long = 900,
    private val gravityAlpha: Double = 0.005,
    private val smoothAlpha: Double = 0.25,
    private val minTravelM: Double = 0.2,
) {
    private var negMs = 0.0
    private var negPeak = 0.0
    /** Estimated travel of the last finished rep, metres (for the live screen and tests). */
    var lastTravelM = 0.0; private set
    private var g: DoubleArray? = null
    private var v = 0.0
    private var sign = 0
    private var sawNegative = false
    private var peak = 0.0
    private var repStart = Long.MIN_VALUE
    private var maxSway = 0.0
    private var jerkSum = 0.0
    private var jerkN = 0
    private var lastV = 0.0
    private var lastT = Long.MIN_VALUE
    private var breaks = 0
    val events = mutableListOf<RepEvent>()
    val smoothness = mutableListOf<Int>()
    val reps: Int get() = events.count { it.counted }
    val stopped: Boolean get() = breaks >= ChallengeRules.FORM_BREAK_LIMIT

    /** Vertical (gravity-aligned) acceleration after smoothing; exposed for the live graph. */
    val vertical: Double get() = v

    fun feed(ax: Double, ay: Double, az: Double, t: Long): RepEvent? {
        val gv = g ?: doubleArrayOf(ax, ay, az).also { g = it; lastT = t; repStart = t }
        gv[0] += gravityAlpha * (ax - gv[0]); gv[1] += gravityAlpha * (ay - gv[1]); gv[2] += gravityAlpha * (az - gv[2])
        val gn = sqrt(gv[0] * gv[0] + gv[1] * gv[1] + gv[2] * gv[2]).coerceAtLeast(1e-6)
        val along = (ax * gv[0] + ay * gv[1] + az * gv[2]) / gn
        val lin = along - gn
        // Sideways: what is left of the linear acceleration after removing the vertical part.
        val lx = ax - gv[0] - lin * gv[0] / gn; val ly = ay - gv[1] - lin * gv[1] / gn; val lz = az - gv[2] - lin * gv[2] / gn
        maxSway = maxOf(maxSway, sqrt(lx * lx + ly * ly + lz * lz))
        v += smoothAlpha * (lin - v)
        val dt = (t - lastT).coerceAtLeast(1) / 1000.0
        if (v < -lobe) { negMs += dt * 1000; negPeak = maxOf(negPeak, -v) }
        jerkSum += abs(v - lastV) / dt; jerkN++
        lastV = v; lastT = t
        peak = maxOf(peak, abs(lin))

        val s = when { v > lobe -> 1; v < -lobe -> -1; else -> 0 }
        if (s == 0 || s == sign) return null
        val ended = sign
        sign = s
        if (ended == -1) sawNegative = true
        // A + lobe has started after a − lobe: the previous rep is complete.
        if (s == 1 && sawNegative && ended == -1) return finishRep(t)
        return null
    }

    private fun finishRep(t: Long): RepEvent? {
        sawNegative = false
        if (stopped) return null
        val dur = t - repStart
        val sec = negMs / 1000.0
        lastTravelM = 2 * negPeak * sec * sec / (kotlin.math.PI * kotlin.math.PI)
        negMs = 0.0; negPeak = 0.0
        val fault = when {
            peak > kip -> "Kip or jump: too explosive"
            maxSway > sway -> "Swinging"
            dur < minRepMs -> "Too fast: half rep"
            lastTravelM < minTravelM -> "Short range: half rep"
            else -> null
        }
        val jerk = if (jerkN > 0) jerkSum / jerkN else 0.0
        val smooth = (100 - jerk * 4).roundToInt().coerceIn(0, 100)
        val ev = RepEvent(t, if (fault == null) BeatGrade.GOOD else BeatGrade.MISS, fault == null, fault)
        if (fault == null) { breaks = 0; smoothness += smooth } else breaks++
        events += ev
        repStart = t; peak = 0.0; maxSway = 0.0; jerkSum = 0.0; jerkN = 0
        return ev
    }

    val averageSmoothness: Int? get() = smoothness.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
}

/**
 * Hold sensor: the phone lies against the thigh or torso. During calibration the gravity direction
 * of the correct position is averaged. While holding, the clock only runs when the current gravity
 * direction is within [windowDeg] of it; out of the window for longer than [graceMs] is a form break,
 * and [ChallengeRules.FORM_BREAK_LIMIT] breaks end the hold.
 */
class HoldTiltMonitor(private val windowDeg: Double = 12.0, private val graceMs: Long = 1500) {
    private val calib = mutableListOf<DoubleArray>()
    private var base: DoubleArray? = null
    private var lastT: Long? = null
    private var outSince: Long? = null
    private var breakCounted = false
    var heldMs = 0L; private set
    var breaks = 0; private set
    var inside = false; private set
    var angle = 0.0; private set
    val calibrated: Boolean get() = base != null
    val stopped: Boolean get() = breaks >= ChallengeRules.FORM_BREAK_LIMIT

    fun calibrate(gx: Double, gy: Double, gz: Double) { calib += doubleArrayOf(gx, gy, gz) }

    fun finishCalibration() {
        if (calib.isEmpty()) return
        base = norm(doubleArrayOf(calib.sumOf { it[0] }, calib.sumOf { it[1] }, calib.sumOf { it[2] }))
    }

    fun feed(gx: Double, gy: Double, gz: Double, t: Long) {
        val b = base ?: return
        val d = norm(doubleArrayOf(gx, gy, gz))
        angle = acos((d[0] * b[0] + d[1] * b[1] + d[2] * b[2]).coerceIn(-1.0, 1.0)) * 180.0 / kotlin.math.PI
        inside = angle <= windowDeg
        val prev = lastT
        lastT = t
        if (stopped) return
        if (inside) {
            if (prev != null) heldMs += t - prev
            outSince = null; breakCounted = false
        } else {
            val since = outSince ?: t.also { outSince = it }
            if (!breakCounted && t - since > graceMs) { breaks++; breakCounted = true }
        }
    }

    private fun norm(v: DoubleArray): DoubleArray {
        val n = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]).coerceAtLeast(1e-9)
        return doubleArrayOf(v[0] / n, v[1] / n, v[2] / n)
    }
}

/** Tap mode: taps closer than [minRepSeconds] are double taps, not reps. */
fun cleanTaps(tapsMs: List<Long>, minRepSeconds: Double): List<Long> {
    val out = mutableListOf<Long>()
    val min = (minRepSeconds * 1000).toLong()
    tapsMs.sorted().forEach { t -> if (out.isEmpty() || t - out.last() >= min) out += t }
    return out
}
