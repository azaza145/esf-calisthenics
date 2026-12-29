package com.esf.calisthenics.core.domain.challenge

import kotlin.math.PI
import kotlin.math.cos

/**
 * Debug replay for camera mode: synthetic BlazePose landmark sequences (side view, normalised image
 * coordinates) that go through the real smoother, framing check and rep / hold rules, so the camera
 * pipeline can be exercised without a person in front of the lens.
 */
enum class PoseReplayScript(val title: String, val expect: String) {
    CLEAN("Clean reps", "5 full-range reps"),
    HALF("Clean + half reps", "half reps: \"Short range\" no rep"),
    SAG("Hips sagging", "1 clean, then sagging reps: set ends after 2"),
    HOLD("Hold, then break", "L-sit in the window for 8 s, then legs drop"),
}

object PoseReplay {
    const val FPS = 30
    const val FRAME_MS = 1000L / FPS
    private const val LEAD_MS = 1500L
    private const val REP_MS = 2000L

    /** Which exercises a replay can drive. */
    fun supports(e: PoseExercise, s: PoseReplayScript) = when (s) {
        PoseReplayScript.HOLD -> e == PoseExercise.L_SIT
        else -> e == PoseExercise.PUSH_UP || e == PoseExercise.DIP || e == PoseExercise.ANY && s == PoseReplayScript.CLEAN
    }

    /** Landmarks at [t] ms after the replay started, or null once the script is over. */
    fun frame(s: PoseReplayScript, t: Long): List<Landmark>? {
        if (s == PoseReplayScript.HOLD) {
            if (t > 14000) return null
            return lSit(legDrop = if (t < 9500) 0.0 else ((t - 9500) / 1500.0).coerceAtMost(1.0))
        }
        val reps = 5
        val tr = t - LEAD_MS
        if (tr >= reps * REP_MS + 1500) return null
        if (tr < 0 || tr >= reps * REP_MS) return pushUp(0.0)
        val k = (tr / REP_MS).toInt()
        val phase = (tr % REP_MS) / REP_MS.toDouble()
        val wave = (1 - cos(2 * PI * phase)) / 2
        return when (s) {
            PoseReplayScript.HALF -> pushUp(wave * if (k % 2 == 1) 0.5 else 1.0)
            PoseReplayScript.SAG -> pushUp(wave, hipDrop = if (k >= 1) 0.12 * wave else 0.0)
            else -> pushUp(wave)
        }
    }

    private fun blank() = MutableList(PoseIndex.COUNT) { Landmark(0.5, 0.5, 0.95) }

    /** Side-view push-up, elbow bend 0 (top) .. 1 (bottom, about 70°), plus any hip sag. */
    fun pushUp(bend: Double, hipDrop: Double = 0.0): List<Landmark> = blank().also { l ->
        val shY = 0.55 + 0.15 * bend
        val sh = Landmark(0.3, shY); val wr = Landmark(0.3, 0.8)
        val el = Landmark(0.3 + 0.12 * bend, (shY + 0.8) / 2)
        val hip = Landmark(0.55, shY + (0.78 - shY) * (0.25 / 0.55) + hipDrop)
        val ank = Landmark(0.85, 0.78)
        val knee = Landmark((hip.x + ank.x) / 2, (hip.y + ank.y) / 2)
        set(l, sh, el, wr, hip, knee, ank, Landmark(0.22, shY - 0.03))
    }

    /** Side-view L-sit: torso upright, legs straight forward; [legDrop] 0..1 lowers the legs to the floor. */
    fun lSit(legDrop: Double): List<Landmark> = blank().also { l ->
        val sh = Landmark(0.42, 0.42); val hip = Landmark(0.45, 0.66)
        val el = Landmark(0.43, 0.54); val wr = Landmark(0.44, 0.67)
        val ankY = 0.66 + 0.2 * legDrop
        val ank = Landmark(0.8, ankY)
        val knee = Landmark((hip.x + ank.x) / 2, (hip.y + ankY) / 2)
        set(l, sh, el, wr, hip, knee, ank, Landmark(0.42, 0.36))
    }

    private fun set(l: MutableList<Landmark>, sh: Landmark, el: Landmark, wr: Landmark, hip: Landmark, knee: Landmark, ank: Landmark, nose: Landmark) {
        listOf(
            PoseIndex.L_SHOULDER to sh, PoseIndex.R_SHOULDER to sh, PoseIndex.L_ELBOW to el, PoseIndex.R_ELBOW to el,
            PoseIndex.L_WRIST to wr, PoseIndex.R_WRIST to wr, PoseIndex.L_HIP to hip, PoseIndex.R_HIP to hip,
            PoseIndex.L_KNEE to knee, PoseIndex.R_KNEE to knee, PoseIndex.L_ANKLE to ank, PoseIndex.R_ANKLE to ank, PoseIndex.NOSE to nose,
        ).forEach { (i, p) -> l[i] = p }
    }
}
