package com.esf.calisthenics.core.domain.training

import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Domain
import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.SoreArea
import com.esf.calisthenics.core.model.Tier

/**
 * Keeps an athlete training around a sore wrist, elbow or shoulder.
 *
 * A move that loads the joint is replaced by the hardest one of its kind that spares it, or by work for the legs and the
 * trunk when there is none. Which moves are gentle is listed one by one, so a move nobody thought about counts as loading:
 *  - Wrist: no body weight on a bent wrist, no palms-up grip on a straight bar. Hangs, rows and push-ups with a straight wrist stay.
 *  - Elbow: no gripping under load, no dips, no leaning on it. Push-ups on two arms stay.
 *  - Shoulder: nothing overhead, no hanging, no dips. Rows and push-ups stay.
 * The reasons and their sources are in docs/MOVES_RESEARCH.md. The lists are our own careful choice, not medical advice.
 * The level tests, duels and records stay as they are, or their results could not be compared.
 */
class JointCare(
    val sore: Set<SoreArea> = emptySet(),
    private val gear: GearFit = GearFit.NONE,
    /** True for an athlete who trains without jumps. */
    private val quiet: Boolean = false,
) {
    /** True when [x] spares every sore joint. */
    fun easy(x: Exercise): Boolean = loaded(x).isEmpty()

    /** The sore joints that [x] would load. */
    fun loaded(x: Exercise): Set<SoreArea> = sore.filterTo(mutableSetOf()) { !gentle(it, x) }

    /**
     * [x] itself when it spares the sore joints, otherwise what takes its place: never harder than [x] or above [tier], counted
     * in the same unit, possible with the athlete's equipment, and not one of [taken] as long as anything else is left.
     * [fast]: for training at full speed, where a pull or a push is the wrong thing for any sore joint of the arm.
     */
    fun swap(x: Exercise, tier: Tier = Tier.LEGEND, taken: Set<String> = emptySet(), fast: Boolean = false): Exercise {
        if (sore.isEmpty()) return x
        val quickArms = fast && (x.domain == Domain.PULL || x.domain == Domain.PUSH)
        if (easy(x) && x.id !in taken && !quickArms) return adapted(x)
        fun List<String>.fitting(most: Tier) = map(::known).filter {
            it.unit == x.unit && it.level <= most && easy(it) && gear.can(it) && !(quiet && BodyFit.jumps(it.id))
        }
        val level = (ExerciseCatalog.find(x.id) ?: x).level
        // A full push-up is a beginner's move, but not every beginner's: their circuits start on a bench.
        val alike = (if (quickArms) fastLegs else instead.getValue(x.domain)).fitting(minOf(level, tier)).filter { tier > Tier.BEGINNER || it.id != "pushup" }
        val around = aroundIt.fitting(tier)
        return adapted((alike + around).firstOrNull { it.id !in taken } ?: around.first())
    }

    /** The same move, done in the way that spares the joint. */
    private fun adapted(x: Exercise): Exercise = when {
        SoreArea.WRIST in sore && x.id in onFists -> x.copy(name = "${x.name}, straight wrists", cue = "On your fists on something soft, or holding two handles")
        x.id in slowPush -> x.copy(cue = "Slow, and only as deep as feels fine")
        SoreArea.SHOULDER in sore && x.id == "hollow_hold" -> x.copy(cue = "Arms beside your body, lower back down")
        else -> x
    }

    companion object {
        val NONE = JointCare()

        /** After this many days the app says to see a doctor (NHS: shoulder pain that isn't better after two weeks). */
        const val LONG_DAYS = 14

        fun of(a: Athlete): JointCare = JointCare(a.sore.keys, GearFit.of(a), BodyFit.lowImpact(a))

        /** Starts or stops going easy on [area]. Choosing it again keeps the first day. */
        fun set(a: Athlete, area: SoreArea, on: Boolean, today: Long): Athlete =
            a.copy(sore = if (!on) a.sore - area else if (area in a.sore) a.sore else a.sore + (area to today))

        /** "wrist", "wrist and elbow" or "wrist, elbow and shoulder". Null when nothing is sore. */
        fun words(a: Athlete): String? = a.sore.keys.sorted().map { it.word }.let {
            if (it.isEmpty()) null else if (it.size == 1) it.single() else it.dropLast(1).joinToString() + " and " + it.last()
        }

        /** The joints that have been sore for [LONG_DAYS] or more. */
        fun long(a: Athlete, today: Long): Set<SoreArea> = a.sore.filterValues { today - it >= LONG_DAYS }.keys

        fun gentle(area: SoreArea, x: Exercise): Boolean = when {
            x.custom -> false
            x.domain == Domain.LEGS -> x.id !in heldLegs
            else -> x.id in spares.getValue(area)
        }

        private fun known(id: String): Exercise = requireNotNull(ExerciseCatalog.find(id)) { "Unknown exercise $id" }

        /** Leg moves that load the arms: a weight in the hands or on the shoulders, or a fall caught with the hands. */
        private val heldLegs = setOf("barbell_squat", "weighted_pistol", "weighted_lunge", "weighted_calf_raise", "nordic_curl")

        private val slowPush = setOf("wall_pushup", "incline_pushup", "knee_pushup", "pushup")
        private val onFists = slowPush + "pushup_hold"
        private val onYourBack = setOf("crunch", "lying_leg_raise", "bicycle_crunch", "russian_twist", "hollow_hold")
        private val onYourFeet = setOf("high_knees", "butt_kicks", "skater_jump", "squat_jump", "tuck_jump", "march_in_place", "sprint_in_place")
        private val armsOverhead = setOf("jumping_jack", "step_jack", "star_jump", "dead_bug", "v_up", "hollow_rock", "arch_hold", "superman_hold")
        private val rows = setOf("australian_row", "ring_row", "pbar_row", "table_row")

        private val spares: Map<SoreArea, Set<String>> = mapOf(
            SoreArea.WRIST to onFists + onYourBack + onYourFeet + armsOverhead + rows + setOf(
                "parallette_pushup", "ring_pushup", "bar_dip", "support_hold", "pbar_knee_raise",
                "dead_hang", "active_hang", "flexed_arm_hang", "scapula_pullup", "band_pullup", "negative_pullup", "pullup", "wide_pullup",
                "ring_pullup", "chest_to_bar", "lsit_pullup", "ring_face_pull", "prone_pull",
                "plank", "hanging_knee_raise", "hanging_leg_raise", "toes_to_bar", "wall_bar_leg_raise", "shadow_boxing", "child_pose", "arm_sweep",
            ),
            SoreArea.ELBOW to slowPush + onYourBack + onYourFeet + armsOverhead + setOf("scapula_pushup", "prone_pull", "child_pose", "arm_sweep", "wall_shoulder_stretch", "cobra_stretch"),
            SoreArea.SHOULDER to slowPush + onYourBack + onYourFeet + rows + "plank",
        )

        /** What can take the place of a move of each kind, hardest first. */
        private val instead: Map<Domain, List<String>> = mapOf(
            Domain.PULL to listOf(
                "chest_to_bar", "ring_pullup", "pullup", "negative_pullup", "ring_row", "australian_row", "pbar_row", "table_row", "prone_pull",
                "flexed_arm_hang", "dead_hang", "arch_hold", "superman_hold",
            ),
            Domain.PUSH to listOf("bar_dip", "parallette_pushup", "pushup", "incline_pushup", "knee_pushup", "wall_pushup", "support_hold", "pushup_hold"),
            Domain.LEGS to listOf("pistol_squat", "bulgarian_split_squat", "air_squat"),
            Domain.CORE to listOf("toes_to_bar", "v_up", "hanging_knee_raise", "lying_leg_raise", "bicycle_crunch", "crunch", "hollow_hold", "plank", "superman_hold"),
            Domain.ENDURANCE to listOf("tuck_jump", "squat_jump", "skater_jump", "high_knees", "butt_kicks", "march_in_place", "sprint_in_place"),
        )

        /** Legs and trunk, without equipment and without the arms: what is left when a whole kind of moves has to rest. */
        private val aroundIt = listOf(
            "cossack_squat", "single_leg_glute_bridge", "reverse_lunge", "single_leg_calf_raise", "glute_bridge", "calf_raise", "hamstring_walkout", "bicycle_crunch",
            "split_squat_hold", "wall_sit", "calf_raise_hold", "horse_stance",
        )

        private val fastLegs = listOf("squat_jump", "skater_jump", "air_squat", "reverse_lunge", "march_in_place")

        /** The moves above, for the tests. */
        internal val listed: Set<String> = spares.values.flatten().toSet() + instead.values.flatten() + aroundIt + fastLegs + heldLegs
        internal val withoutArms: List<String> = aroundIt
    }
}
