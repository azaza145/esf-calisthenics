package com.esf.calisthenics.core.domain.challenge

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Debug simulator scripts: synthetic sensor traces that go through the real detectors, so every
 * sensor mode can be shown on an emulator. A result produced this way is flagged
 * [ReviewFlag.SIMULATED] and never counts as verified.
 */
enum class SimScript(val title: String, val mode: SensorMode, val expect: String) {
    POCKET_CLEAN("Clean reps", SensorMode.POCKET, "6 smooth reps after the buzz, then idle end"),
    POCKET_HALF("Clean + half reps", SensorMode.POCKET, "every other rep is a short half rep: no rep"),
    POCKET_KIP("Kipping", SensorMode.POCKET, "explosive reps: nothing is counted"),
    POCKET_SWING("Swinging", SensorMode.POCKET, "legs kick or swing: nothing is counted"),
    BEAT_PERFECT("On the beat", SensorMode.TOUCH_TO_SCORE, "8 Perfect touches, combo builds"),
    BEAT_MIXED("Perfect / Good / Miss", SensorMode.TOUCH_TO_SCORE, "a Perfect, a Good and a Miss, repeated"),
    BEAT_OFF("Off the beat", SensorMode.TOUCH_TO_SCORE, "rushed touches: 2 misses end the set"),
    HOLD_STEADY("Steady hold", SensorMode.HOLD_TILT, "20 s inside the window, then two breaks"),
    HOLD_DRIFT("Hold that drifts", SensorMode.HOLD_TILT, "drifts out twice early: hold ends"),
    ;

    companion object {
        fun forMode(m: SensorMode) = entries.filter { it.mode == m }
    }
}

object SimulatedSignals {
    const val HZ = 50
    const val STEP_MS = 1000L / HZ
    private const val G = 9.81
    /** The time to pocket the phone, and a moment of standing still. */
    private const val LEAD_MS = PocketCounter.POCKET_MS + 2000L
    private const val REPS = 6

    /** Vertical acceleration of one smooth rep: up [upMs] then down, [amp] metres of travel. */
    private fun rep(tc: Long, upMs: Long, amp: Double): Double {
        if (tc < 0 || tc >= 2 * upMs) return 0.0
        val w = PI / (upMs / 1000.0)
        val a = amp / 2 * w * w
        val s = (tc % upMs) / 1000.0
        return if (tc < upMs) a * cos(w * s) else -a * cos(w * s)
    }

    /** Angle of the thigh in one rep, from upright to [deg] and back. */
    private fun swing(tc: Long, halfMs: Long, deg: Double): Double =
        if (tc < 0 || tc >= 2 * halfMs) 0.0 else deg * (1 - cos(PI * tc / halfMs)) / 2 * PI / 180

    /** Accelerometer (x, y, z) in m/s², phone upright in a pocket, [t] ms after the script started, as [move] makes it feel. */
    fun accel(s: SimScript, t: Long, move: PocketMove = PocketMove.PULL): FloatArray {
        val tr = t - LEAD_MS
        val cycle = 3600L
        val k = if (tr < 0) -1 else tr / cycle
        val tc = if (tr < 0 || k >= REPS) -1 else tr % cycle
        val half = s == SimScript.POCKET_HALF && k % 2 == 1L
        val thigh: Double
        val lift: Double
        if (move == PocketMove.LEG || move == PocketMove.BURPEE || move == PocketMove.RHYTHM) {
            lift = 0.0
            thigh = when {
                s == SimScript.POCKET_KIP -> swing(tc, 300, 90.0)
                s == SimScript.POCKET_SWING || half -> swing(tc, 900, 42.0)
                else -> swing(tc, 1300, 90.0)
            }
        } else {
            val up = when {
                s == SimScript.POCKET_KIP -> rep(tc, 600, 0.75)
                half -> rep(tc, 900, 0.15)
                else -> rep(tc, 1300, 0.5)
            }
            lift = if (move == PocketMove.DIP) -up else up
            thigh = if (s == SimScript.POCKET_SWING) swing(tc, 1300, 60.0) else 0.0
        }
        return floatArrayOf(((G + lift) * sin(thigh)).toFloat(), ((G + lift) * cos(thigh)).toFloat(), 0f)
    }

    /** Proximity: true while the chest is near the phone, [t] ms after the counter started. */
    fun near(s: SimScript, tempo: Tempo, t: Long): Boolean {
        val period = (tempo.period * 1000).toLong()
        val first = (tempo.down * 1000).toLong()
        for (k in 0 until 8) {
            val bottom = first + k * period
            val offset = when (s) {
                SimScript.BEAT_MIXED -> when (k % 3) { 0 -> -100L; 1 -> 550L; else -> 1300L }
                SimScript.BEAT_OFF -> -1400L
                else -> -100L
            }
            val touch = bottom + offset
            if (t in touch until touch + 500) return true
        }
        return false
    }

    /** Gravity (x, y, z) for the hold sensor, [t] ms after the script started (2 s calibration first). */
    fun gravity(s: SimScript, t: Long): FloatArray {
        val wobble = 3.0 * sin(2 * PI * t / 2300.0)
        val out = when (s) {
            SimScript.HOLD_DRIFT -> t in 7000L until 10000L || t >= 12000L
            else -> t in 22000L until 25000L || t >= 27000L
        }
        val deg = if (out) 25.0 + wobble else wobble
        val r = deg * kotlin.math.PI / 180.0
        return floatArrayOf((G * sin(r)).toFloat(), (G * cos(r)).toFloat(), 0f)
    }
}
