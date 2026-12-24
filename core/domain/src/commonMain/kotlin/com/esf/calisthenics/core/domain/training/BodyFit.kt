package com.esf.calisthenics.core.domain.training

import com.esf.calisthenics.core.domain.currentYear
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Domain
import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.Tier
import kotlin.math.roundToInt

/**
 * What an athlete's age, height and weight change in their workouts.
 *
 * The level tests are done with the athlete's own body, so they already contain its weight and length. Correcting for
 * those again would count them twice. What the numbers add is what a test can't know:
 *  - Weight gained or lost since the test. In calisthenics the body is the load, so the tested repetitions are carried
 *    over to the new load with the Epley formula (one-rep maximum = load × (1 + reps / 30)).
 *  - Impact: no jumping from 60, or with a BMI of 30 and more, below the Advanced tier. The athlete can choose otherwise.
 *  - Recovery: longer rests from 50 and again from 65, and a smaller automatic overload under 18 and from 65.
 *  - Balance work from 65, which public health guidance asks for at that age (CDC, WHO).
 *  - Where to put the bar and the hands, and how many kilos a repetition moves.
 * The exact thresholds and factors are our own careful choices, not medical advice.
 */
data class BodyFit(
    /** Target multiplier per domain, from the change in body weight since the test. */
    val load: Map<Domain, Double> = emptyMap(),
    val lowImpact: Boolean = false,
    val rest: Double = 1.0,
    val maxOverloadSessions: Int = CircuitGenerator.MAX_OVERLOAD_SESSIONS,
    val balance: Boolean = false,
    /** What was changed and why, in plain words for the athlete. */
    val notes: List<String> = emptyList(),
) {
    fun load(d: Domain): Double = load[d] ?: 1.0

    fun restSeconds(usual: Int): Int = if (usual == 0) 0 else ((usual * rest) / 5).roundToInt() * 5

    companion object {
        val NONE = BodyFit()
        const val LOW_IMPACT_AGE = 60
        const val LOW_IMPACT_BMI = 30.0
        const val BALANCE_AGE = 65

        /** The exercise that replaces a jumping one. Null = leave it out. */
        private val quiet: Map<String, String?> = mapOf(
            "jumping_jack" to "step_jack", "high_knees" to "march_in_place", "squat_jump" to "air_squat",
            "burpee" to "step_back_burpee", "tuck_jump" to "mountain_climber", "burpee_pullup" to "step_back_burpee",
            "muscle_up_burpee" to "mountain_climber", "skater_jump" to "reverse_lunge", "box_jump" to "step_up",
            "jump_180" to null, "jump_360" to null,
        )

        fun jumps(id: String) = id in quiet

        /** [x] itself, its version without a jump, or null when there is none. */
        fun withoutJump(x: Exercise): Exercise? =
            if (x.id !in quiet) x else quiet[x.id]?.let { requireNotNull(ExerciseCatalog.find(it)) { "Unknown exercise $it" } }

        /** True when the app would leave out jumping if the athlete had not chosen. */
        fun suggestsLowImpact(a: Athlete, year: Int = currentYear()): Boolean {
            val b = a.body ?: return false
            // Someone who tested at Advanced or above has shown that they handle these loads.
            if (a.tier >= Tier.ADVANCED) return false
            return (b.age(year) ?: 0) >= LOW_IMPACT_AGE || (b.bmi ?: 0.0) >= LOW_IMPACT_BMI
        }

        fun lowImpact(a: Athlete, year: Int = currentYear()): Boolean = a.body?.lowImpact ?: suggestsLowImpact(a, year)

        /** Share of [reps] still possible when the body weighs [ratio] times less (tested weight / weight now). */
        internal fun repsFactor(reps: Double, ratio: Double): Double {
            val r = reps.coerceAtLeast(3.0)
            return (30 * (ratio * (1 + r / 30) - 1) / r).coerceIn(0.6, 1.25)
        }

        private fun loads(a: Athlete): Map<Domain, Double> {
            val b = a.body ?: return emptyMap()
            val tested = b.testedWeightKg ?: return emptyMap()
            val now = b.weightKg ?: return emptyMap()
            val ratio = tested / now
            if (ratio in 0.98..1.02) return emptyMap() // a day's normal change
            fun reps(t: AssessmentTest) = a.assessment?.scores?.firstOrNull { it.test == t }?.raw ?: 10.0
            return mapOf(
                Domain.PULL to repsFactor(reps(AssessmentTest.PULL_UPS), ratio),
                Domain.PUSH to repsFactor(reps(AssessmentTest.DIPS), ratio),
                Domain.LEGS to repsFactor(reps(AssessmentTest.PISTOL_SQUATS), ratio),
                // Holds and conditioning are limited by time more than by one hard repetition.
                Domain.CORE to ratio.coerceIn(0.8, 1.15),
                Domain.ENDURANCE to ratio.coerceIn(0.8, 1.15),
            )
        }

        fun of(a: Athlete, year: Int = currentYear()): BodyFit {
            val b = a.body ?: return NONE
            val age = b.age(year)
            val load = loads(a)
            val low = lowImpact(a, year)
            val heavy = (b.bmi ?: 0.0) >= LOW_IMPACT_BMI && a.tier < Tier.ADVANCED
            val byAge = when { age == null || age < 50 -> 0.0; age < 65 -> 0.15; else -> 0.3 }
            val rest = 1.0 + byAge + if (heavy) 0.15 else 0.0
            val gentle = age != null && (age < 18 || age >= 65)
            val balance = age != null && age >= BALANCE_AGE
            val notes = buildList {
                load[Domain.PULL]?.let { f ->
                    val percent = ((f - 1) * 100).roundToInt()
                    if (percent < 0) add("Pull targets $percent%: you weigh more than at your last test, so every rep is harder.")
                    else if (percent > 0) add("Pull targets +$percent%: you weigh less than at your last test, so every rep is easier.")
                }
                if (low) add("No jumping: the same work, easier on your joints.")
                if (rest > 1.0) add("Rests are ${((rest - 1) * 100).roundToInt()}% longer, so each set is as good as the first.")
                if (gentle) add(if (age!! < 18) "Targets grow in smaller steps while your body is growing. Clean form first." else "Targets grow in smaller steps, to give joints and tendons time.")
                if (balance) add("Two short rounds of balance work at the end.")
            }
            return BodyFit(load, low, rest, if (gentle) CircuitGenerator.MAX_OVERLOAD_SESSIONS / 2 else CircuitGenerator.MAX_OVERLOAD_SESSIONS, balance, notes)
        }

        /** Share of body weight moved by one repetition. Push-ups: Ebben et al., Kinetic analysis of several variations of push-ups. */
        private val share = mapOf("pushup" to 0.64, "wide_pushup" to 0.64, "incline_pushup" to 0.41, "pullup" to 1.0, "chinup" to 1.0, "chest_to_bar" to 1.0)

        /** Rules of thumb from body height, to start from: text around the height share. */
        private val setUp: Map<String, Pair<Double, String>> = mapOf(
            "pullup" to (1.3 to "bar about %s high to hang freely"), "chinup" to (1.3 to "bar about %s high to hang freely"),
            "chest_to_bar" to (1.3 to "bar about %s high to hang freely"),
            "australian_row" to (0.55 to "bar about %s high"), "incline_pushup" to (0.35 to "hands on something about %s high"),
            "pushup" to (0.27 to "hands about %s apart"), "bulgarian_split_squat" to (0.27 to "bench about %s high"),
        )

        private fun length(cm: Double, imperial: Boolean) =
            if (imperial) "${(cm / 2.54).roundToInt()} in" else "${(cm / 5).roundToInt() * 5} cm"

        /** "About 48 kg per rep, hands about 45 cm apart", or null when there is nothing to say. */
        fun tip(exerciseId: String, a: Athlete): String? {
            val b = a.body ?: return null
            val kg = share[exerciseId]?.let { s -> b.weightKg?.times(s) }
                ?.let { if (b.imperial) "about ${(it * 2.20462).roundToInt()} lb per rep" else "about ${it.roundToInt()} kg per rep" }
            val place = setUp[exerciseId]?.let { (k, text) -> b.heightCm?.let { text.replace("%s", length(it * k, b.imperial)) } }
            return listOfNotNull(kg, place).takeIf { it.isNotEmpty() }?.joinToString(", ")?.replaceFirstChar(Char::uppercase)
        }
    }
}
