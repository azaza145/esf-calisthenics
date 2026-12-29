package com.esf.calisthenics.core.domain.training

import com.esf.calisthenics.core.domain.growth.Weekly
import com.esf.calisthenics.core.domain.skills.SkillPath
import com.esf.calisthenics.core.domain.skills.SkillPaths
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.BlockFormat
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.Tier
import kotlin.math.roundToInt

/** Training that serves one quality. [restDays] = full days to leave between two sessions of it. */
enum class Focus(val title: String, val why: String, val how: String, val restDays: Int) {
    TENDONS(
        "Tendons", "Strong tendons carry levers, planches and hard landings. They adapt more slowly than muscles.",
        "Hold still and push hard, without pain. Sharp or growing pain means stop.", 2,
    ),
    EXPLOSIVE(
        "Explosive power", "Speed turns strength into muscle-ups, claps and 360s.",
        "Every rep as fast as you can. End the set when you slow down.", 2,
    ),
    COORDINATION(
        "Coordination", "Balance, turning and moving opposite limbs together prepare you for freestyle.",
        "Slow and clean first, then faster. Quality counts, not sweat.", 0,
    ),
    FREESTYLE(
        "Freestyle 360", "From a clean swing to a full turn in the air, one quarter turn at a time.",
        "Low bar, soft floor or mats, and someone watching. Stop when your grip gets tired.", 2,
    ),
    FLEXIBILITY(
        "Flexibility", "Longer holds let you fold deeper and lift your legs higher, for pikes, straddles and bridges.",
        "Hold where it pulls, never where it hurts, and breathe slowly. Do it after training or on its own day, not right before hard sets. Both sides count.", 0,
    ),
    MOBILITY(
        "Mobility", "Wrists, shoulders, hips and ankles that move freely make every skill easier to learn.",
        "Slow and smooth, a little further each time. Good as a warm-up or on a rest day.", 0,
    ),
}

/**
 * Today's session for one [focus]. [restDaysLeft] above 0 asks the athlete to wait.
 * [path] is the ladder of turns, for freestyle only.
 */
data class FocusPlan(val focus: Focus, val workout: Circuit, val restDaysLeft: Int, val path: SkillPath? = null)

/**
 * Special sessions beside the rated circuits, with other exercises every week (freestyle climbs its ladder instead). Like any self-chosen circuit they earn XP and never move Elo.
 * They only ask for what the athlete has (see [GearFit]) and spare a sore joint (see [JointCare]); hangs get added weight for those who want it and are ready.
 * Tendon sessions are hard holds: reviews find that the load on the tendon drives its adaptation, not the
 * type of contraction (for example PMC9474511, on leg tendons). The holds, times and rest days are our own choice.
 * Flexibility: three holds of a stretch, repeated through the week. Researchers agreed in 2025 on more, three times two minutes; these
 * sessions are shorter so that they get done (docs/MUSCLES.md). The app promises no better posture, recovery or protection from injury.
 */
object FocusTraining {
    private const val DAY_MS = 86_400_000L

    /** [weeks]: the exercises with their usual target, one list a week, then from the start again. */
    private class Session(val name: String, val sets: Int, val rest: Int, val weeks: Map<Tier, List<List<Pair<String, Int>>>>)

    private fun stretches(s: Int, deep: Pair<String, Int>? = null) = listOf(
        listOf("hip_flexor_stretch" to s, "forward_fold" to s, "wall_shoulder_stretch" to s, deep ?: ("cobra_stretch" to s)),
        listOf("couch_stretch" to s, "downward_dog" to s, "seated_shoulder_stretch" to s, "child_pose" to s),
        listOf("calf_stretch" to s, "forward_fold" to s, "deep_squat_hold" to s, deep ?: ("cobra_stretch" to s)),
        listOf("hip_flexor_stretch" to s, "downward_dog" to s, "knee_hug" to s, "wall_shoulder_stretch" to s),
    )

    private fun joints(n: Int, own: Pair<String, Int>) = listOf(
        listOf("wrist_rock" to n, "arm_sweep" to n, "squat_to_stand" to n, "leg_swing" to n, "rock_back" to n, own),
        listOf("dog_to_plank" to n, "hip_hinge" to n, "arm_sweep" to n, "deep_squat_hold" to n * 3, "wrist_rock" to n, own),
        listOf("leg_swing" to n, "rock_back" to n, "scapula_pullup" to n / 2, "squat_to_stand" to n, "arm_sweep" to n, own),
        listOf("wrist_rock" to n, "dog_to_plank" to n, "leg_swing" to n, "hip_hinge" to n, "deep_squat_hold" to n * 3, own),
    )

    private val sessions = mapOf(
        Focus.TENDONS to Session("Hard holds", 4, 90, mapOf(
            Tier.BEGINNER to listOf(
                listOf("pushup_hold" to 20, "dead_hang" to 20, "split_squat_hold" to 20, "calf_raise_hold" to 25),
                listOf("flexed_arm_hang" to 8, "wall_handstand" to 15, "calf_raise_hold" to 30, "plank" to 30),
                listOf("dead_hang" to 25, "crow_pose" to 10, "split_squat_hold" to 25, "pushup_hold" to 20),
                listOf("wall_handstand" to 20, "flexed_arm_hang" to 10, "split_squat_hold" to 25, "calf_raise_hold" to 30),
            ),
            Tier.INTERMEDIATE to listOf(
                listOf("planche_lean" to 15, "flexed_arm_hang" to 15, "split_squat_hold" to 35, "calf_raise_hold" to 40),
                listOf("ring_support_hold" to 15, "dead_hang" to 45, "l_sit" to 10, "calf_raise_hold" to 40),
                listOf("planche_lean" to 18, "dead_hang" to 40, "hollow_hold" to 30, "split_squat_hold" to 35),
                listOf("wall_handstand" to 40, "flexed_arm_hang" to 18, "pushup_hold" to 35, "calf_raise_hold" to 45),
            ),
            Tier.ADVANCED to listOf(
                listOf("planche_lean" to 25, "flexed_arm_hang" to 25, "ring_support_hold" to 20, "calf_raise_hold" to 45),
                listOf("back_lever" to 8, "planche_lean" to 25, "l_sit" to 20, "split_squat_hold" to 45),
                listOf("ring_support_hold" to 25, "v_sit" to 6, "flexed_arm_hang" to 28, "calf_raise_hold" to 45),
                listOf("back_lever" to 10, "pushup_hold" to 45, "dead_hang" to 60, "split_squat_hold" to 45),
            ),
            Tier.LEGEND to listOf(
                listOf("planche_lean" to 40, "flexed_arm_hang" to 40, "ring_support_hold" to 35, "calf_raise_hold" to 45),
                listOf("front_lever" to 10, "planche_lean" to 40, "v_sit" to 12, "calf_raise_hold" to 45),
                listOf("straddle_planche" to 6, "back_lever" to 15, "ring_support_hold" to 40, "split_squat_hold" to 60),
                listOf("front_lever" to 12, "straddle_planche" to 6, "flexed_arm_hang" to 45, "calf_raise_hold" to 45),
            ),
        )),
        Focus.EXPLOSIVE to Session("Fast and fresh", 5, 120, mapOf(
            Tier.BEGINNER to listOf(
                listOf("skater_jump" to 6, "incline_pushup" to 6, "jump_180" to 4),
                listOf("jump_180" to 4, "wide_pushup" to 5, "high_knees" to 20),
                listOf("skater_jump" to 8, "pushup" to 5, "jumping_jack" to 15),
                listOf("air_squat" to 8, "incline_pushup" to 8, "jump_180" to 5),
            ),
            Tier.INTERMEDIATE to listOf(
                listOf("box_jump" to 5, "clap_pushup" to 4, "squat_jump" to 5),
                listOf("jump_360" to 3, "clap_pushup" to 4, "pullup" to 4),
                listOf("squat_jump" to 6, "chinup" to 4, "decline_pushup" to 6),
                listOf("box_jump" to 6, "burpee" to 5, "clap_pushup" to 5),
            ),
            Tier.ADVANCED to listOf(
                listOf("explosive_pullup" to 4, "clap_pushup" to 6, "box_jump" to 6),
                listOf("chest_to_bar" to 4, "tuck_jump" to 6, "clap_pushup" to 7),
                listOf("bar_muscle_up" to 2, "jump_360" to 4, "clap_pushup" to 6),
                listOf("explosive_pullup" to 5, "tuck_jump" to 6, "straight_bar_dip" to 6),
            ),
            Tier.LEGEND to listOf(
                listOf("clap_pullup" to 3, "superman_pushup" to 3, "box_jump" to 8),
                listOf("bar_muscle_up" to 4, "tuck_jump" to 8, "clap_pushup" to 10),
                listOf("explosive_pullup" to 6, "superman_pushup" to 3, "jump_360" to 6),
                listOf("muscle_up_burpee" to 2, "clap_pushup" to 10, "box_jump" to 8),
            ),
        )),
        Focus.COORDINATION to Session("Control", 3, 45, mapOf(
            Tier.BEGINNER to listOf(
                listOf("single_leg_reach" to 8, "crab_toe_touch" to 10, "dead_bug" to 10, "jump_180" to 4),
                listOf("crow_pose" to 8, "mountain_climber" to 16, "single_leg_reach" to 8, "crab_toe_touch" to 10),
                listOf("dead_bug" to 12, "reverse_lunge" to 10, "wall_handstand" to 15, "jump_180" to 4),
                listOf("crab_toe_touch" to 12, "single_leg_reach" to 10, "step_jack" to 16, "crow_pose" to 10),
            ),
            Tier.INTERMEDIATE to listOf(
                listOf("single_leg_reach" to 12, "sit_through" to 8, "cartwheel" to 4, "jump_360" to 3),
                listOf("handstand" to 8, "crab_toe_touch" to 16, "archer_pushup" to 6, "jump_180" to 6),
                listOf("cartwheel" to 5, "dead_bug" to 16, "crow_pose" to 20, "jump_360" to 3),
                listOf("sit_through" to 10, "single_leg_reach" to 12, "handstand" to 10, "mountain_climber" to 24),
            ),
            Tier.ADVANCED to listOf(
                listOf("handstand" to 15, "sit_through" to 14, "cartwheel" to 6, "jump_360" to 5),
                listOf("pistol_squat" to 5, "handstand" to 18, "typewriter_pushup" to 5, "jump_360" to 5),
                listOf("shrimp_squat" to 5, "cartwheel" to 8, "crab_toe_touch" to 20, "handstand" to 15),
                listOf("sit_through" to 16, "pistol_squat" to 6, "crow_pose" to 30, "jump_360" to 5),
            ),
            Tier.LEGEND to listOf(
                listOf("handstand" to 30, "sit_through" to 20, "cartwheel" to 10, "jump_360" to 8),
                listOf("freestanding_hspu" to 3, "pistol_squat" to 8, "cartwheel" to 10, "jump_360" to 8),
                listOf("handstand" to 35, "shrimp_squat" to 8, "typewriter_pushup" to 8, "sit_through" to 20),
                listOf("pistol_squat" to 10, "handstand" to 30, "crab_toe_touch" to 24, "jump_360" to 8),
            ),
        )),
        // The same areas for everyone, longer with the level. The deep ones need shoulders and a back that are used to it.
        Focus.FLEXIBILITY to Session("Long holds", 3, 15, mapOf(
            Tier.BEGINNER to stretches(30),
            Tier.INTERMEDIATE to stretches(40),
            Tier.ADVANCED to stretches(50, "bridge" to 15),
            Tier.LEGEND to stretches(60, "bridge" to 30),
        )),
        Focus.MOBILITY to Session("Open the joints", 2, 15, mapOf(
            Tier.BEGINNER to joints(8, "scapula_pushup" to 8),
            Tier.INTERMEDIATE to joints(10, "cossack_squat" to 6),
            Tier.ADVANCED to joints(12, "cossack_squat" to 10),
            Tier.LEGEND to joints(12, "skin_the_cat" to 3),
        )),
    )

    /** The exercises of the week of [nowMillis]. They change on Monday, without internet. */
    private fun Session.items(tier: Tier, nowMillis: Long): List<Pair<String, Int>> =
        weeks.getValue(tier).let { it[Weekly.weekIndex(nowMillis / DAY_MS).mod(it.size)] }

    fun plan(a: Athlete, focus: Focus, nowMillis: Long): FocusPlan {
        val path = if (focus == Focus.FREESTYLE) SkillPaths.of(a, SkillPaths.FREESTYLE, nowMillis) else null
        val quiet = BodyFit.lowImpact(a)
        val gear = GearFit.of(a)
        val workout = path?.workout ?: sessions.getValue(focus).let { s ->
            CircuitBuilder.build(
                "focus-${focus.name.lowercase()}", focus.title,
                listOf(BlockDraft(s.name, BlockFormat.SETS, s.sets, s.rest, items(a, focus, s.items(a.tier, nowMillis), quiet, gear))),
            )
        }
        val today = nowMillis / DAY_MS
        val last = a.workouts.filter { it.circuitName == workout.name }.maxOfOrNull { it.atMillis / DAY_MS }
        val left = if (last == null) 0 else (last + focus.restDays + 1 - today).toInt().coerceIn(0, focus.restDays + 1)
        return FocusPlan(focus, workout, left, path)
    }

    private fun items(a: Athlete, focus: Focus, listed: List<Pair<String, Int>>, quiet: Boolean, gear: GearFit): List<Pair<Exercise, Int>> {
        // A table can tip and a head can hit the floor when every rep is as fast as possible.
        val fast = focus == Focus.EXPLOSIVE
        val taken = (listed.map { it.first } + if (fast) listOf("table_row", "wall_hspu") else emptyList()).toMutableSet()
        val care = JointCare.of(a)
        if (focus == Focus.FLEXIBILITY || focus == Focus.MOBILITY) return opening(listed, care, gear, a, taken)
        return listed.mapNotNull { (id, usual) ->
            val first = requireNotNull(ExerciseCatalog.find(id)) { "Unknown exercise $id" }
            val possible = gear.swap(first, a.tier, taken)
            taken += possible.id
            val calm = (if (quiet) BodyFit.withoutJump(possible) else possible) ?: return@mapNotNull null
            val spared = care.swap(calm, a.tier, taken - calm.id, fast)
            taken += spared.id
            val x = if (focus == Focus.TENDONS) gear.heavier(spared).takeIf(care::easy) ?: spared else spared
            val amount = GearFit.amount(GearFit.amount(usual, first, possible), calm, spared)
            x to target(amount, ExerciseProgress.stats(a, x.id).overallBest, x.unit)
        }.distinctBy { it.first.id }
    }

    /**
     * Stretches keep their time: more is not the aim, so the best round of the log doesn't count. What a sore joint or missing equipment
     * rules out becomes another stretch, never a strength exercise.
     */
    private fun opening(listed: List<Pair<String, Int>>, care: JointCare, gear: GearFit, a: Athlete, taken: MutableSet<String>): List<Pair<Exercise, Int>> {
        val usual = listed.first { Mobility.has(it.first) }.second
        return listed.mapNotNull { (id, n) ->
            val x = requireNotNull(ExerciseCatalog.find(id)) { "Unknown exercise $id" }
            if (gear.can(x) && care.easy(x)) x to n
            else Mobility.ids.map { ExerciseCatalog.find(it)!! }.firstOrNull { it.unit == x.unit && it.id !in taken && gear.can(it) && care.easy(it) }
                ?.let { taken += it.id; it to if (Mobility.has(id)) n else usual }
        }
    }

    fun all(a: Athlete, nowMillis: Long): List<FocusPlan> = Focus.entries.map { plan(a, it, nowMillis) }

    /** 80% of the best round once there is one, between half and one and a half times the usual target. */
    internal fun target(usual: Int, best: Int?, unit: MeasureUnit): Int {
        if (best == null || best <= 0) return usual
        val least = if (unit == MeasureUnit.SECONDS) 5 else 1
        return (best * 0.8).roundToInt().coerceIn(maxOf(least, usual / 2), maxOf(least, usual * 3 / 2))
    }
}
