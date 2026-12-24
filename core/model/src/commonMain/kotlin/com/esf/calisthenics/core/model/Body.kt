package com.esf.calisthenics.core.model

import kotlinx.serialization.Serializable

/**
 * What the athlete told us about their body. Everything is optional, stays on the phone and is never on the share card.
 * It shapes the 3D athlete (BodyShape) and the workouts (BodyFit). Always metric; [imperial] only changes the display.
 */
@Serializable
data class BodyProfile(
    /** The birth year rather than the age, so that the age stays right. */
    val birthYear: Int? = null,
    val heightCm: Int? = null,
    val weightKg: Double? = null,
    val imperial: Boolean = false,
    /** Give the athlete on screen this build. */
    val onAthlete: Boolean = true,
    /** No jumping: true or false is the athlete's own choice, null lets the app decide. */
    val lowImpact: Boolean? = null,
    /** Body weight when the last level test was done: the test results belong to that weight. */
    val testedWeightKg: Double? = null,
) {
    fun age(year: Int): Int? = birthYear?.let { year - it }?.takeIf { it in 0..120 }

    val bmi: Double? get() {
        val h = (heightCm ?: return null) / 100.0
        return (weightKg ?: return null) / (h * h)
    }

    /** True once at least one of the three numbers is known. */
    val known: Boolean get() = birthYear != null || heightCm != null || weightKg != null

    /** A level test was just done at the current weight. */
    fun testedNow() = copy(testedWeightKg = weightKg)

    companion object {
        /** The app is for people aged 13 and over (see docs/STORE_LISTING.md). */
        val AGES = 13..90
        val HEIGHTS_CM = 130..215
        val WEIGHTS_KG = 35..180
    }
}
