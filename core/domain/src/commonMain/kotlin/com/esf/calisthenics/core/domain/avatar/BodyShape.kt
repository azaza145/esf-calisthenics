package com.esf.calisthenics.core.domain.avatar

import com.esf.calisthenics.core.model.BodyProfile
import com.esf.calisthenics.core.model.Domain
import kotlin.math.roundToInt

/**
 * The athlete's build as weights the renderer can mix. [heavy], [light], [soft] and [old] are the morph targets of the
 * realistic body, in the order of [weights] (built by tools/makehuman/morphs.py). All 0 = the athletic base body.
 */
data class BodyShape(
    /** Relative to a person of [BASE_CM]. */
    val height: Float = 1f,
    val heavy: Float = 0f,
    val light: Float = 0f,
    /** Less muscle definition than the base body, for athletes who are still building it. */
    val soft: Float = 0f,
    val old: Float = 0f,
    /** 0 .. 0.8: how grey the hair is, in steps so that the hair is not repainted for every year. */
    val grey: Float = 0f,
) {
    fun weights(): FloatArray = floatArrayOf(heavy, light, soft, old)

    /** Thickness of arms and legs, and of the waist, for the bodies without morph targets. */
    val limb: Float get() = 1f + 0.2f * heavy - 0.14f * light - 0.05f * soft
    val waist: Float get() = 1f + 0.42f * heavy - 0.1f * light + 0.03f * soft

    fun lerp(o: BodyShape, t: Float): BodyShape {
        fun m(a: Float, b: Float) = a + (b - a) * t
        return BodyShape(m(height, o.height), m(heavy, o.heavy), m(light, o.light), m(soft, o.soft), m(old, o.old), o.grey)
    }

    /** Too close to [o] to see a difference. */
    fun near(o: BodyShape): Boolean =
        kotlin.math.abs(height - o.height) < 0.002f && weights().zip(o.weights()).all { (a, b) -> kotlin.math.abs(a - b) < 0.005f }

    companion object {
        val NEUTRAL = BodyShape()
        const val BASE_CM = 175f

        /** 0..1 from the strength tests. Without a test, a trained but not exceptional body. */
        fun muscle(scores: Map<Domain, Double>): Float {
            val s = listOf(Domain.PUSH, Domain.PULL, Domain.LEGS).mapNotNull { scores[it] }
            return if (s.isEmpty()) 0.5f else (s.average() / 100.0).coerceIn(0.0, 1.0).toFloat()
        }

        private fun ramp(v: Double, from: Double, to: Double) = ((v - from) / (to - from)).coerceIn(0.0, 1.0).toFloat()

        /**
         * Weight for height (BMI) can't tell muscle from fat, so the strength tests decide how much of a high one is
         * drawn as muscle: the same 90 kg looks powerful on a strong athlete. Under 18 weight changes the figure only
         * half as much, because adult ranges don't fit a growing body.
         */
        fun of(body: BodyProfile?, muscle: Float, year: Int): BodyShape {
            if (body == null || !body.known || !body.onAthlete) return NEUTRAL
            val age = body.age(year)
            val growing = age != null && age < 18
            // Without a height the drawing assumes the reference one, so that the weight always shows.
            val bmi = body.bmi ?: body.copy(heightCm = body.heightCm ?: BASE_CM.toInt()).bmi
            val strength = if (growing) 0.5f else 1f
            val heavy = if (bmi == null) 0f else ramp(bmi, 23.5, 37.0) * (1f - 0.55f * muscle) * strength
            val light = if (bmi == null) 0f else ramp(-bmi, -21.0, -16.0) * strength
            return BodyShape(
                height = ((body.heightCm ?: BASE_CM.toInt()) / BASE_CM).coerceIn(0.75f, 1.22f),
                heavy = heavy, light = light,
                soft = if (bmi == null) 0f else (1f - muscle) * 0.8f * (1f - 0.5f * maxOf(heavy, light)),
                // The "old" target is a 90-year-old and the base body is about 25: age moves between them.
                old = if (age == null) 0f else ramp(age.toDouble(), 28.0, 90.0),
                grey = if (age == null) 0f else (ramp(age.toDouble(), 38.0, 75.0) * 4).roundToInt() / 4f * 0.8f,
            )
        }
    }
}
