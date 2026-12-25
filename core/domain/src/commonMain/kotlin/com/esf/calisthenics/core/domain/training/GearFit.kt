package com.esf.calisthenics.core.domain.training

import com.esf.calisthenics.core.domain.currentYear
import com.esf.calisthenics.core.domain.training.ExerciseLibrary.Slot
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Domain
import com.esf.calisthenics.core.model.Equipment
import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.GearProfile
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.Tier
import kotlin.math.roundToInt

/**
 * Fits a workout to the equipment an athlete has, and to added weight when they want it.
 *
 * Until they choose ([GearProfile] is null), a full park is assumed. After that, a move that needs something they don't
 * have is replaced by the hardest move of its kind that they can do with what they have, never above the circuit's tier.
 */
class GearFit(
    val gear: GearProfile? = null,
    /** Next added weight in kilos per weighted exercise. Empty = bodyweight only. */
    val loads: Map<String, Double> = emptyMap(),
) {
    fun has(e: Equipment): Boolean = gear == null || e in everywhere || e in gear.owned

    fun can(x: Exercise): Boolean = missing(x).isEmpty()

    /** What [x] asks for that the athlete doesn't have. */
    fun missing(x: Exercise): List<Equipment> =
        if (x.id in onTheFloor) emptyList()
        else (listOf(x.equipment) + x.alsoNeeds).filterNot { e -> has(e) || sameOn(x, e).any(::has) }

    /** [usual] itself when it can be done, otherwise what replaces it. [taken] are moves already in the workout. */
    fun fit(slot: Slot, usual: Exercise, taken: Set<String> = emptySet()): Exercise {
        val full = ExerciseCatalog.find(usual.id) ?: usual
        if (can(full)) return usual
        val options = instead.getValue(slot).map(::known).filter { can(it) && it.level <= full.level }
        return options.firstOrNull { it.id !in taken } ?: options.firstOrNull() ?: usual
    }

    /** [missing] in words, with what would do as well: "Pull-up bar or Rings". */
    fun missingName(x: Exercise): String =
        missing(x).joinToString(" + ") { e -> (listOf(e) + sameOn(x, e)).joinToString(" or ") { it.displayName } }

    /**
     * [x] itself when it can be done, otherwise the hardest move that trains the same thing with what the athlete has:
     * never harder than [x] or above [tier], counted in the same unit. For workouts without slots.
     */
    fun swap(x: Exercise, tier: Tier = Tier.LEGEND, taken: Set<String> = emptySet()): Exercise = if (can(x)) x else standIn(x, tier, taken)

    /** The move that takes the place of [x], also when only its weight is the problem. */
    fun standIn(x: Exercise, tier: Tier = Tier.LEGEND, taken: Set<String> = emptySet()): Exercise {
        val options = alike(x).map(::known).filter { it.id != x.id && can(it) && it.level <= minOf(x.level, tier) }
        return options.firstOrNull { it.id !in taken } ?: options.firstOrNull() ?: x
    }

    /** [x] with added weight, when the athlete wants it and is ready for it. Otherwise [x]. */
    fun heavier(x: Exercise): Exercise {
        val id = loaded[x.id] ?: return x
        return loads[id]?.let { kg -> known(id).takeIf(::can)?.let { with(it, kg) } } ?: x
    }

    /** The version of a main lift with added weight, or null to stay with bodyweight. */
    fun weighted(slot: Slot): Exercise? = heavy[slot].orEmpty().firstNotNullOfOrNull { id ->
        loads[id]?.let { kg -> known(id).takeIf(::can)?.let { with(it, kg) } }
    }

    companion object {
        val NONE = GearFit()
        const val FIRST_KG = 2.5
        const val STEP_KG = 2.5
        const val MIN_AGE = 18

        /** A wall, and a chair or a step in place of a bench. */
        private val everywhere = setOf(Equipment.NONE, Equipment.WALL, Equipment.BENCH)

        /** Parallettes make these easier, but the floor is enough. */
        private val onTheFloor = setOf(
            "l_sit", "tuck_l_sit", "v_sit", "straddle_l_sit", "manna",
            "tuck_planche", "adv_tuck_planche", "straddle_planche", "full_planche", "one_arm_planche",
        )

        /** Hangs and levers that are the same exercise on a bar and on rings. */
        private val barOrRings = setOf(
            "dead_hang", "flexed_arm_hang", "one_arm_hang", "inverted_hang", "german_hang", "skin_the_cat", "back_lever_tuck", "back_lever",
            "tuck_front_lever", "adv_tuck_front_lever", "straddle_front_lever", "front_lever", "front_lever_row", "front_lever_pullup",
            "one_arm_front_lever",
        )

        /** Other equipment on which [x] stays the same exercise as on [e]. */
        private fun sameOn(x: Exercise, e: Equipment): List<Equipment> = when {
            x.id in barOrRings && e == Equipment.BAR -> listOf(Equipment.RINGS)
            x.id in barOrRings && e == Equipment.RINGS -> listOf(Equipment.BAR)
            e == Equipment.PARALLETTES -> listOf(Equipment.DIP_BARS)
            x.id == "pbar_handstand" -> listOf(Equipment.PARALLETTES)
            else -> emptyList()
        }

        /** Moves that train the same thing as [x], hardest first. The last one needs no equipment. */
        private fun alike(x: Exercise): List<String> {
            val seconds = x.unit == MeasureUnit.SECONDS
            return when {
                x.id == "bar_muscle_up" -> listOf("ring_muscle_up") + pulls
                x.id == "ring_muscle_up" -> listOf("bar_muscle_up") + pulls
                x.id == "weighted_muscle_up" -> listOf("strict_muscle_up", "ring_strict_muscle_up") + pulls
                x.domain == Domain.PULL && !seconds -> pulls
                "front_lever" in x.id -> listOf("hollow_hold", "plank")
                x.domain == Domain.PULL -> listOf("flexed_arm_hang", "arch_hold", "superman_hold")
                "hand" in x.id || "shoulder_stand" in x.id -> listOf("handstand", "wall_handstand")
                x.domain == Domain.PUSH && seconds -> listOf("planche_lean", "pushup_hold")
                "dip" in x.id -> listOf("ring_dip", "bar_dip", "wall_hspu", "sphinx_pushup", "bench_dip")
                x.domain == Domain.PUSH -> listOf("pseudo_planche_pushup", "archer_pushup", "pushup")
                x.domain == Domain.LEGS -> listOf("pistol_squat", "bulgarian_split_squat", "air_squat")
                "flag" in x.id -> listOf("side_plank")
                x.domain == Domain.CORE && seconds -> listOf("hollow_hold", "plank")
                x.domain == Domain.CORE -> listOf("v_up", "lying_leg_raise")
                else -> listOf("devil_press_bw", "burpee", "mountain_climber")
            }
        }

        private val pulls = listOf(
            "ring_archer_pullup", "archer_pullup", "chest_to_bar", "ring_pullup", "pullup", "ring_row", "australian_row", "pbar_row", "table_row", "prone_pull",
        )

        /** Bodyweight move to its weighted version. The hang follows the pull-up: who is ready for one is ready for the other. */
        private val loaded = mapOf(
            "pullup" to "weighted_pullup", "chest_to_bar" to "weighted_pullup",
            "bar_dip" to "weighted_dip", "straight_bar_dip" to "weighted_dip", "ring_dip" to "weighted_ring_dip",
            "dead_hang" to "weighted_hang",
        )

        /** [amount] of [from] as an amount of the easier [to]: half as much again for each level between them. */
        fun amount(amount: Int, from: Exercise, to: Exercise): Int {
            val levels = from.level.ordinal - to.level.ordinal
            if (from.id == to.id || levels <= 0) return amount
            val more = (amount * (1 + 0.5 * levels)).roundToInt()
            return if (to.unit == MeasureUnit.SECONDS) more.coerceAtMost(maxOf(60, amount)) else more
        }

        /** Hardest first. */
        private val instead: Map<Slot, List<String>> = mapOf(
            Slot.PULL_MAIN to listOf("ring_archer_pullup", "ring_pullup", "ring_row", "pbar_row", "table_row"),
            Slot.PULL_ALT to listOf("ring_pullup", "ring_row", "ring_face_pull", "pbar_row", "prone_pull", "table_row"),
            Slot.PUSH_MAIN to listOf("pushup", "knee_pushup"),
            Slot.PUSH_DIP to listOf("ring_dip", "bar_dip", "wall_hspu", "sphinx_pushup", "bench_dip"),
            Slot.LEGS to listOf("pistol_squat", "bulgarian_split_squat", "air_squat"),
            Slot.CORE_DYNAMIC to listOf("v_up", "lying_leg_raise"),
            Slot.CORE_HOLD to listOf("hollow_hold", "plank"),
            Slot.CONDITIONING to listOf("devil_press_bw", "burpee", "mountain_climber"),
            Slot.CONDITIONING_ALT to listOf("devil_press_bw", "squat_jump", "high_knees"),
        )

        private val heavy: Map<Slot, List<String>> = mapOf(
            Slot.PULL_MAIN to listOf("weighted_pullup"),
            Slot.PUSH_DIP to listOf("weighted_dip", "weighted_ring_dip"),
            Slot.LEGS to listOf("weighted_pistol", "weighted_split_squat"),
        )

        /** The clean repetitions of a test that a weighted move asks for first. */
        val ready: Map<String, Pair<AssessmentTest, Int>> = mapOf(
            "weighted_pullup" to (AssessmentTest.PULL_UPS to 10),
            "weighted_dip" to (AssessmentTest.DIPS to 12),
            "weighted_ring_dip" to (AssessmentTest.DIPS to 20),
            "weighted_pistol" to (AssessmentTest.PISTOL_SQUATS to 10),
            "weighted_split_squat" to (AssessmentTest.PISTOL_SQUATS to 3),
        )

        private fun known(id: String): Exercise = requireNotNull(ExerciseCatalog.find(id)) { "Unknown exercise $id" }

        /** The equipment in a few words, for a line under a workout. */
        fun summary(gear: GearProfile?): String {
            val owned = gear?.owned?.sortedBy { it.ordinal } ?: return "full park"
            return when (owned.size) {
                0 -> "no equipment"
                1, 2 -> owned.joinToString(" and ") { it.displayName.lowercase() }
                else -> "your ${owned.size} kinds of equipment"
            }
        }

        fun kg(x: Double): String = if (x % 1.0 == 0.0) "${x.toInt()} kg" else "$x kg"

        /** [x] with [kg] added. The id stays, so its progress is kept together. */
        fun with(x: Exercise, kg: Double): Exercise {
            val name = ExerciseCatalog.find(x.id)?.name ?: x.name
            return if (kg <= 0) x.copy(name = name, loadKg = 0.0) else x.copy(name = "$name +${kg(kg)}", loadKg = kg)
        }

        private fun tested(a: Athlete, t: AssessmentTest): Double = (a.verification ?: a.assessment)?.scores?.firstOrNull { it.test == t }?.raw ?: 0.0

        /**
         * The weight to use next: a light first one, then 2.5 kg more each time every repetition was done, and 2.5 kg
         * less after a session under 60%.
         */
        fun nextLoad(a: Athlete, id: String): Double {
            // An empty barbell weighs 20 kg, and moves up in steps of 5.
            val bar = known(id).equipment == Equipment.BARBELL
            val step = if (bar) 2 * STEP_KG else STEP_KG
            val max = if (bar) 300.0 else (a.gear?.maxKg ?: 20.0).coerceAtLeast(FIRST_KG)
            val last = a.workouts.asSequence().filterNot { it.suspicious }.flatMap { it.items.asSequence() }.firstOrNull { it.exerciseId == id && it.loadKg > 0 }
            val next = when {
                last == null && bar -> 20.0
                last == null -> ready[id]?.let { (test, reps) -> if (tested(a, test) >= reps * 1.5) 2 * FIRST_KG else FIRST_KG } ?: FIRST_KG
                last.target > 0 && last.total >= last.target -> last.loadKg + step
                last.target > 0 && last.total < last.target * 0.6 -> last.loadKg - step
                else -> last.loadKg
            }
            return next.coerceIn(if (bar) 20.0 else FIRST_KG, max)
        }

        /** Too young for added weight without a coach. Our own careful choice, not medical advice. */
        fun tooYoung(a: Athlete, year: Int = currentYear()): Boolean = (a.body?.age(year) ?: MIN_AGE) < MIN_AGE

        fun of(a: Athlete, year: Int = currentYear()): GearFit {
            val gear = a.gear ?: return NONE
            if (!gear.addWeight || Equipment.WEIGHT !in gear.owned || tooYoung(a, year)) return GearFit(gear)
            val lifts = ready.filterValues { (test, reps) -> tested(a, test) >= reps }.keys
            val holds = if ("weighted_pullup" in lifts) setOf("weighted_hang") else emptySet()
            return GearFit(gear, (lifts + holds).associateWith { nextLoad(a, it) })
        }

        /** What the choice changes, in plain words. */
        fun notes(a: Athlete, year: Int = currentYear()): List<String> {
            val gear = a.gear ?: return listOf("Workouts expect a full park: bar, parallel bars and rings. Tell the app what you have.")
            val fit = of(a, year)
            return buildList {
                if (listOf(Equipment.BAR, Equipment.RINGS, Equipment.DIP_BARS).none { it in gear.owned }) {
                    add("No bar yet: rows under a heavy, stable table and floor pulls take the place of pull-ups.")
                }
                if (gear.addWeight) add(
                    when {
                        Equipment.WEIGHT !in gear.owned -> "Choose the belt or vest too, and strength workouts will add weight."
                        tooYoung(a, year) -> "Under 18, workouts stay with your own body weight. Clean form comes first."
                        fit.loads.isEmpty() -> "Added weight starts at 10 clean pull-ups, 12 dips or 3 pistol squats in your level test. Until then, your own body is enough."
                        else -> "Strength workouts add weight to your main lifts, starting light. Do every rep and the next one adds ${kg(STEP_KG)}."
                    },
                )
            }
        }
    }
}
