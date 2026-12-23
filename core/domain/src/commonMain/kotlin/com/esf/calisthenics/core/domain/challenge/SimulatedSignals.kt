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
    POCKET_CLEAN("Clean reps", SensorMode.POCKET, "6 smooth reps, then idle end"),
    POCKET_HALF("Clean + half reps", SensorMode.POCKET, "every other rep is a short half rep: no rep"),
    POCKET_KIP("Kipping", SensorMode.POCKET, "explosive reps: no rep, set ends after 2"),
    POCKET_SWING("Swinging", SensorMode.POCKET, "body swing: no rep, set ends after 2"),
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
    private const val LEAD_MS = 3000L
    private const val REPS = 6

    /** Vertical acceleration of one smooth rep: up [upMs] then down, [amp] metres of travel. */
    private fun rep(tc: Long, upMs: Long, amp: Double): Double {
        if (tc < 0 || tc >= 2 * upMs) return 0.0
        val w = PI / (upMs / 1000.0)
        val a = amp / 2 * w * w
        val s = (tc % upMs) / 1000.0
        return if (tc < upMs) a * cos(w * s) else -a * cos(w * s)
    }

    /** Accelerometer (x, y, z) in m/s², phone upright in a pocket, [t] ms after the script started. */
    fun accel(s: SimScript, t: Long): FloatArray {
        val tr = t - LEAD_MS
        val cycle = 3600L
        val k = if (tr < 0) -1 else tr / cycle
        val tc = if (tr < 0) -1 else tr % cycle
        var x = 0.0
        val a = if (k !in 0 until REPS) 0.0 else when (s) {
            SimScript.POCKET_HALF -> if (k % 2 == 0L) rep(tc, 1300, 0.5) else rep(tc, 900, 0.2)
            SimScript.POCKET_KIP -> rep(tc, 600, 0.75)
            SimScript.POCKET_SWING -> { x = 5.5 * sin(2 * PI * tr / 1400.0); rep(tc, 1300, 0.5) }
            else -> rep(tc, 1300, 0.5)
        }
        return floatArrayOf(x.toFloat(), (G + a).toFloat(), 0f)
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
