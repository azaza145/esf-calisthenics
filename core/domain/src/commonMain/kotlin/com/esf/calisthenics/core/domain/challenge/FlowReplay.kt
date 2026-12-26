package com.esf.calisthenics.core.domain.challenge

import com.esf.calisthenics.core.domain.skills.PictoLimb
import com.esf.calisthenics.core.domain.skills.PictoPoint
import com.esf.calisthenics.core.domain.skills.Pictogram
import com.esf.calisthenics.core.domain.training.MoveGuide
import com.esf.calisthenics.core.domain.training.MoveGuides

/**
 * Debug replay for Free Flow: the figures drawn for the exercises, seen by the camera. They go through the real smoother
 * and [FlowCounter], so the page can be tried without a person in front of the lens.
 */
object FlowReplay {
    /** A short training: the exercise, its reps, and the rest after it. */
    private val SCRIPT = listOf("pushup" to 5, "air_squat" to 6, "pullup" to 4)
    private const val REST_MS = 2_500L

    /** The body at [t] ms after the start, or null once the training is over. */
    fun frame(t: Long): List<Landmark>? {
        var left = t
        for ((id, reps) in SCRIPT) {
            val g = MoveGuides.of(id) ?: continue
            val length = g.loopMillis.toLong() * reps
            if (left < length + REST_MS) return landmarks(g, left.coerceAtMost(length))
            left -= length + REST_MS
        }
        return null
    }

    fun landmarks(g: MoveGuide, millis: Long): List<Landmark>? = landmarks(g.at(millis))

    /** Null when the drawing is not of one body with arms and legs. */
    fun landmarks(p: Pictogram): List<Landmark>? {
        if (p.limbs.size < 6) return null
        val shoulder = p.limbs[1].a
        val hip = p.limbs[1].b
        // After the neck and the trunk, every arm and leg is drawn in two parts.
        val parts = p.limbs.drop(2).chunked(2).filter { it.size == 2 }
        val arms = parts.filter { it[0].a == shoulder }
        val legs = parts.filter { it[0].a == hip }
        if (arms.isEmpty() || legs.isEmpty()) return null
        val body = MutableList(PoseIndex.COUNT) { Landmark(0.0, 0.0, 0.0) }
        fun put(i: Int, at: PictoPoint) { body[i] = Landmark(at.x / 100.0, at.y / 100.0, 0.95) }
        fun limb(l: List<PictoLimb>, middle: Int, end: Int) { put(middle, l[0].b); put(end, l[1].b) }
        put(PoseIndex.NOSE, p.head)
        put(PoseIndex.L_SHOULDER, shoulder); put(PoseIndex.R_SHOULDER, shoulder)
        put(PoseIndex.L_HIP, hip); put(PoseIndex.R_HIP, hip)
        limb(arms.first(), PoseIndex.L_ELBOW, PoseIndex.L_WRIST); limb(arms.last(), PoseIndex.R_ELBOW, PoseIndex.R_WRIST)
        limb(legs.first(), PoseIndex.L_KNEE, PoseIndex.L_ANKLE); limb(legs.last(), PoseIndex.R_KNEE, PoseIndex.R_ANKLE)
        return body
    }
}
