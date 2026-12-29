package com.esf.calisthenics.core.domain.training

import kotlin.math.roundToInt

/**
 * The energy of a workout, as a range because nothing better is known: no phone measures it. From the time, the body weight and how
 * hard it felt, with the values of the 2024 Compendium of Physical Activities for calisthenics (codes 02020, 02022, 02024) and
 * circuit training with body weight (02032): 1 MET is about 1 kcal per kg and hour, rest included.
 */
data class EnergyUsed(val from: Int, val to: Int) {
    val text: String get() = "About $from to $to kcal, a rough estimate from your time, weight and effort"

    companion object {
        fun of(weightKg: Double?, seconds: Int, /** 1 to 10, null when the athlete did not say. */ rpe: Int?): EnergyUsed? {
            if (weightKg == null || seconds < 5 * 60) return null
            val (low, high) = when {
                rpe == null -> 3.8 to 7.5
                rpe <= 4 -> 2.8 to 3.8
                rpe <= 7 -> 3.8 to 6.0
                else -> 6.0 to 7.5
            }
            // A workout left open for hours was not three hours of work.
            val hours = seconds.coerceAtMost(2 * 3600) / 3600.0
            fun tens(met: Double) = (met * weightKg * hours / 10).roundToInt() * 10
            return EnergyUsed(tens(low), tens(high)).takeIf { it.to > it.from }
        }
    }
}
