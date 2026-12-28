package com.esf.calisthenics.core.domain.skills

import com.esf.calisthenics.core.domain.training.BlockDraft
import com.esf.calisthenics.core.domain.training.CircuitBuilder
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.domain.training.ExerciseProgress
import com.esf.calisthenics.core.domain.training.GearFit
import com.esf.calisthenics.core.domain.training.JointCare
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.BlockFormat
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.Equipment
import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.Skill
import kotlin.math.roundToInt

/** One step toward a skill: reach [goal] in a single round of [exercise]. */
data class PathStep(val exercise: Exercise, val goal: Int, val best: Int?, val done: Boolean)

/**
 * The way from what the athlete can do today to a skill, and today's [workout] on it.
 * [current] is null when every step is done: time to try the skill itself.
 * [note] says why the workout trains something else than the current step: missing equipment, or too young for weights.
 */
data class SkillPath(val skillId: String, val steps: List<PathStep>, val workout: Circuit, val trainedToday: Boolean, val note: String? = null) {
    val current: PathStep? get() = steps.firstOrNull { !it.done }
    val progress: Float get() = steps.count { it.done }.toFloat() / steps.size
}

/**
 * A specific workout for each skill. Steps go from easy to the skill itself; a step is done when the log, a test or an
 * unlocked skill shows its goal, or a later step's goal on the way. The workout is short on purpose: a few fresh, heavy
 * sets of the current step with long rest, then two supporting moves. Both follow the athlete's equipment ([GearFit]): when
 * the skill itself is possible, a step on the way that isn't gets a stand-in, so nobody is stuck. Like any self-chosen
 * circuit it never moves Elo.
 */
object SkillPaths {
    private const val DAY_MS = 86_400_000L

    /** A path without a skill card: from a swing to a full turn on the bar. */
    const val FREESTYLE = "freestyle_360"

    /** The turns, in order, with the clean repetitions that open the next one. */
    val freestyleMoves: Map<String, Int> =
        linkedMapOf("bar_swing" to 10, "swing_lift" to 6, "swing_90" to 5, "swing_180" to 5, "swing_270" to 3, "swing_360" to 3, "pullup_360" to 1)

    /** [steps]: exercise id to goal. [support]: variants of one supporting move, easiest first. */
    private class Plan(val steps: List<Pair<String, Int>>, vararg val support: List<String>)

    private val push = listOf("incline_pushup", "pushup", "pseudo_planche_pushup")
    private val overhead = listOf("pushup", "pike_pushup", "wall_hspu")
    private val dips = listOf("bench_dip", "bar_dip", "straight_bar_dip")
    private val pull = listOf("australian_row", "pullup", "chest_to_bar")
    private val rows = listOf("australian_row", "pullup", "front_lever_row")
    private val hang = listOf("lying_leg_raise", "hanging_leg_raise", "toes_to_bar")
    private val hollow = listOf("dead_bug", "hollow_hold")

    private val plans: Map<String, Plan> = mapOf(
        "crow" to Plan(listOf("plank" to 45, "frog_stand" to 20, "crow_pose" to 15), push, hollow),
        "wall_handstand" to Plan(listOf("pike_pushup" to 8, "wall_handstand" to 30, "wall_handstand" to 60), push, hollow),
        "lsit_20" to Plan(listOf("support_hold" to 30, "tuck_l_sit" to 20, "l_sit" to 10, "l_sit" to 20), dips, hang),
        "pistol" to Plan(
            listOf("air_squat" to 25, "bulgarian_split_squat" to 12, "assisted_pistol" to 8, "pistol_squat" to 5),
            listOf("glute_bridge", "single_leg_glute_bridge"), listOf("calf_raise", "single_leg_calf_raise"),
        ),
        "muscle_up" to Plan(
            listOf("pullup" to 10, "chest_to_bar" to 6, "straight_bar_dip" to 8, "explosive_pullup" to 5, "bar_muscle_up" to 1), dips, hang,
        ),
        "freestanding_handstand" to Plan(listOf("wall_handstand" to 60, "handstand" to 10, "handstand" to 30), overhead, hollow),
        "human_flag" to Plan(listOf("side_plank" to 45, "pullup" to 8, "human_flag_tuck" to 10, "human_flag" to 5), overhead, hang),
        "back_lever" to Plan(listOf("german_hang" to 30, "skin_the_cat" to 5, "back_lever_tuck" to 15, "back_lever" to 5), pull, hollow),
        "front_lever" to Plan(
            listOf("hollow_hold" to 45, "tuck_front_lever" to 15, "adv_tuck_front_lever" to 10, "straddle_front_lever" to 5, "front_lever" to 5), rows, hang,
        ),
        "straddle_planche" to Plan(
            listOf("crow_pose" to 20, "pseudo_planche_pushup" to 10, "tuck_planche" to 15, "adv_tuck_planche" to 10, "straddle_planche" to 5), overhead, hollow,
        ),
        "one_arm_pullup" to Plan(
            listOf("pullup" to 15, "archer_pullup" to 6, "one_arm_chin_negative" to 4, "one_arm_pullup" to 1), pull, listOf("dead_hang", "towel_hang"),
        ),
        "full_planche" to Plan(listOf("adv_tuck_planche" to 20, "straddle_planche" to 10, "full_planche" to 5), push, hollow),
        "maltese" to Plan(listOf("straddle_planche" to 15, "full_planche" to 10, "maltese" to 3), push, listOf("support_hold", "ring_support_hold")),
        "elbow_lever" to Plan(listOf("plank" to 60, "frog_stand" to 20, "elbow_lever" to 10), push, hollow),
        "ring_support_hold" to Plan(listOf("support_hold" to 30, "ring_support_hold" to 10, "ring_support_hold" to 20), dips, hollow),
        "forearm_stand" to Plan(listOf("pike_pushup" to 8, "wall_handstand" to 30, "forearm_stand" to 20), push, hollow),
        "skin_the_cat" to Plan(listOf("hanging_knee_raise" to 10, "inverted_hang" to 15, "skin_the_cat" to 5), pull, hollow),
        "pull_over" to Plan(listOf("pullup" to 5, "toes_to_bar" to 5, "pull_over" to 3), pull, hang),
        "v_sit" to Plan(listOf("compression_lift" to 15, "l_sit" to 20, "v_sit" to 5), dips, hang),
        "pbar_handstand" to Plan(listOf("wall_handstand" to 60, "handstand" to 20, "pbar_handstand" to 10), overhead, hollow),
        "dragon_flag" to Plan(listOf("lying_leg_raise" to 15, "hollow_hold" to 45, "dragon_flag_hold" to 8, "dragon_flag" to 5), rows, hollow),
        "one_arm_pushup" to Plan(listOf("pushup" to 30, "diamond_pushup" to 15, "archer_pushup" to 8, "one_arm_pushup" to 3), dips, listOf("side_plank")),
        "press_handstand" to Plan(listOf("compression_lift" to 15, "wall_handstand" to 60, "handstand" to 20, "press_handstand" to 1), overhead, hollow),
        "freestanding_hspu" to Plan(listOf("pike_pushup" to 12, "elevated_pike_pushup" to 10, "wall_hspu" to 8, "handstand" to 30, "freestanding_hspu" to 1), push, hollow),
        "ring_muscle_up" to Plan(listOf("ring_support_hold" to 30, "ring_dip" to 8, "ring_pullup" to 10, "ring_muscle_up" to 1), rows, hang),
        "swing_360" to Plan(listOf("bar_swing" to 10, "swing_lift" to 6, "swing_180" to 5, "swing_360" to 1), pull, listOf("dead_hang", "flexed_arm_hang")),
        "weighted_pullup" to Plan(listOf("pullup" to 10, "weighted_pullup" to 5, "weighted_pullup" to 5), rows, hang),
        "weighted_dip" to Plan(listOf("bar_dip" to 12, "weighted_dip" to 5, "weighted_dip" to 5), push, hollow),
        "barbell_squat" to Plan(listOf("air_squat" to 40, "barbell_squat" to 8, "barbell_squat" to 5), listOf("glute_bridge", "single_leg_glute_bridge"), hollow),
        "one_arm_handstand" to Plan(listOf("handstand" to 45, "handstand_shoulder_tap" to 10, "one_arm_handstand" to 5), overhead, listOf("side_plank")),
        "iron_cross" to Plan(listOf("ring_support_hold" to 45, "ring_fly" to 10, "assisted_cross" to 15, "iron_cross" to 3), dips, listOf("ring_row", "ring_pullup")),
        "ring_handstand" to Plan(listOf("handstand" to 30, "pbar_handstand" to 20, "ring_shoulder_stand" to 20, "ring_handstand" to 5), overhead, hollow),
        "front_lever_touch" to Plan(listOf("front_lever" to 10, "front_lever_row" to 10, "front_lever_pullup" to 3, "front_lever_touch" to 2), rows, hang),
        "one_arm_front_lever" to Plan(listOf("front_lever" to 15, "one_arm_hang" to 30, "one_arm_front_lever" to 2), rows, hang),
        "manna" to Plan(listOf("compression_lift" to 20, "reverse_plank" to 45, "v_sit" to 10, "manna" to 3), dips, hang),
        "one_arm_planche" to Plan(listOf("straddle_planche" to 15, "full_planche" to 5, "one_arm_planche" to 1), push, hollow),
        "victorian" to Plan(listOf("front_lever" to 20, "iron_cross" to 5, "victorian" to 2), rows, listOf("support_hold", "ring_support_hold")),
        "inverted_cross" to Plan(listOf("ring_handstand" to 15, "japanese_handstand" to 10, "iron_cross" to 5, "inverted_cross" to 2), overhead, hollow),
        "reverse_planche" to Plan(listOf("reverse_plank" to 60, "manna" to 5, "reverse_planche" to 2), dips, hang),
        "ninety_pushup" to Plan(listOf("wall_hspu" to 10, "freestanding_hspu" to 5, "bent_arm_planche" to 5, "ninety_pushup" to 1), push, hollow),
        "planche_pushup" to Plan(listOf("tuck_planche_pushup" to 8, "straddle_planche_pushup" to 4, "full_planche" to 5, "planche_pushup" to 1), push, hollow),
        "front_lever_pullup" to Plan(listOf("tuck_front_lever" to 20, "front_lever_row" to 8, "front_lever" to 8, "front_lever_pullup" to 3), rows, hang),
        "impossible_dip" to Plan(listOf("bar_dip" to 25, "russian_dip" to 8, "impossible_dip" to 1), listOf("diamond_pushup", "sphinx_pushup"), hollow),
        "hefesto" to Plan(listOf("chinup" to 12, "german_hang" to 45, "korean_dip" to 8, "pelican_curl" to 6, "hefesto" to 1), pull, hollow),
        "muscle_up_360" to Plan(listOf("bar_muscle_up" to 5, "swing_360" to 3, "pullup_360" to 3, "muscle_up_360" to 1), pull, listOf("dead_hang", "flexed_arm_hang")),
        "giant_swing" to Plan(listOf("bar_swing" to 15, "handstand" to 30, "back_hip_circle" to 3, "bar_kip" to 3, "giant_swing" to 1), pull, hollow),
        "gienger" to Plan(listOf("swing_360" to 5, "bar_kip" to 3, "alley_oop" to 3, "gienger" to 1), pull, hang),
        "weighted_muscle_up" to Plan(listOf("strict_muscle_up" to 5, "weighted_pullup" to 5, "weighted_dip" to 5, "weighted_muscle_up" to 1), dips, hang),
        FREESTYLE to Plan(listOf("pullup" to 6) + freestyleMoves.toList(), listOf("jump_180", "jump_360"), listOf("dead_hang", "flexed_arm_hang")),
    )

    fun name(skillId: String) = if (skillId == FREESTYLE) "Freestyle 360" else "Path to ${SkillCatalog.byId(skillId).name}"

    /** The exercise that is the skill itself. Null for a skill without a path. */
    fun goalMove(skillId: String): String? = plans[skillId]?.steps?.last()?.first

    fun of(a: Athlete, skillId: String, nowMillis: Long): SkillPath {
        val plan = plans.getValue(skillId)
        val skill = SkillCatalog.skills.firstOrNull { it.id == skillId }
        // The last step of a weighted skill counts only with the weight it asks for.
        val load = skill?.takeIf { it.loadShare > 0 }?.let { needed(a, it) }
        val gear = GearFit.of(a)
        val asked = standIns(plan, gear)
        fun bestOf(i: Int, id: String) = if (load != null && i == plan.steps.lastIndex) bestWith(a, id, load, skillId) else best(a, id)
        val bests = asked.mapIndexed { i, (x, _) -> bestOf(i, x.id) }
        val reached = asked.indices.lastOrNull { i ->
            val (id, goal) = plan.steps[i]
            (bests[i] ?: 0) >= asked[i].second || (bestOf(i, id) ?: 0) >= goal
        } ?: -1
        val steps = asked.mapIndexed { i, (x, goal) ->
            val kg = if (load != null && i == plan.steps.lastIndex) load else if (x.weighted) GearFit.nextLoad(a, x.id) else 0.0
            PathStep(if (kg > 0) GearFit.with(x, kg) else x, goal, bests[i], i <= reached)
        }
        val name = name(skillId)
        val care = JointCare.of(a)
        val today = spared(a, care, today(a, gear, steps.firstOrNull { !it.done } ?: steps.last()))
        return SkillPath(
            skillId, steps, workout(a, skillId, name, steps, plan, gear, care, today),
            trainedToday = a.workouts.any { it.circuitName == name && it.atMillis / DAY_MS == nowMillis / DAY_MS },
            note = today.note,
        )
    }

    /** The same pull on rings. It takes the place of a step even when the skill itself has to wait for a bar. */
    private val onRings = mapOf("pullup" to "ring_pullup", "chinup" to "ring_pullup", "australian_row" to "ring_row")

    /** The steps with their goals, as far as the equipment allows. The skill itself always stays the last one. */
    private fun standIns(plan: Plan, gear: GearFit): List<Pair<Exercise, Int>> {
        val reachable = gear.can(exercise(plan.steps.last().first))
        val taken = plan.steps.map { it.first }.toMutableSet()
        return plan.steps.mapIndexed { i, (id, goal) ->
            val x = exercise(id)
            val other = when {
                i == plan.steps.lastIndex || gear.can(x) -> x
                reachable -> gear.swap(x, taken = taken)
                else -> onRings[id]?.let(::exercise)?.takeIf(gear::can) ?: x
            }
            taken += other.id
            other to GearFit.amount(goal, x, other)
        }
    }

    /** What today's main sets are made of. */
    private class Today(val exercise: Exercise, val goal: Int, val best: Int?, val note: String? = null, val around: Boolean = false)

    private fun today(a: Athlete, gear: GearFit, step: PathStep): Today {
        val x = step.exercise
        val young = x.weighted && GearFit.tooYoung(a)
        if (gear.can(x) && !young) {
            val most = a.gear?.maxKg
            if (most == null || x.equipment == Equipment.BARBELL || x.loadKg <= most) return Today(x, step.goal, step.best)
            return Today(
                GearFit.with(x, GearFit.nextLoad(a, x.id)), step.goal, best(a, x.id),
                "This step asks for ${GearFit.kg(x.loadKg)} and you can add up to ${GearFit.kg(most)}. Until you have more, you train with what you have.",
            )
        }
        val other = gear.standIn(exercise(x.id), a.tier)
        val goal = if (other.level < x.level) maxOf(GearFit.amount(step.goal, x, other), usualGoal(other)) else step.goal
        return Today(
            other, goal, best(a, other.id),
            if (young) "Under 18, this path stays with your own body weight. Clean form comes first."
            else "This step needs: ${gear.missingName(x)}. Until then, today's workout trains the same strength with what you have.",
        )
    }

    /** The same, around a sore joint: the steps stay, today's workout trains what doesn't load it. */
    private fun spared(a: Athlete, care: JointCare, t: Today): Today {
        val other = care.swap(t.exercise, a.tier)
        if (other.id == t.exercise.id) return Today(other, t.goal, t.best, t.note)
        return Today(
            other, maxOf(GearFit.amount(t.goal, t.exercise, other), usualGoal(other)), best(a, other.id),
            "Going easy on your ${JointCare.words(a)}: today's workout leaves this step out and trains around it.", around = true,
        )
    }

    private fun usualGoal(x: Exercise) = if (x.unit == MeasureUnit.SECONDS) 30 else 12

    private fun exercise(id: String) = requireNotNull(ExerciseCatalog.find(id)) { "Unknown exercise $id" }

    /** Kilos to add for a weighted skill, in steps of 2.5 kg. Without a known body weight, 70 kg is assumed. */
    internal fun needed(a: Athlete, skill: Skill): Double =
        (skill.loadShare * (a.body?.weightKg ?: 70.0) / GearFit.STEP_KG).roundToInt().coerceAtLeast(1) * GearFit.STEP_KG

    private fun bestWith(a: Athlete, exerciseId: String, kg: Double, skillId: String): Int? = listOfNotNull(
        ExerciseProgress.stats(a, exerciseId).points.filter { it.loadKg >= kg }.maxOfOrNull { it.bestRound },
        a.unlockedSkills.filter { it.skillId == skillId }.maxOfOrNull { it.value },
    ).maxOrNull()

    /** Best single round from the log and the tests; an unlocked skill proves its own move. */
    internal fun best(a: Athlete, exerciseId: String): Int? = listOfNotNull(
        ExerciseProgress.stats(a, exerciseId).overallBest?.takeIf { it > 0 },
        plans.entries.firstOrNull { it.value.steps.last().first == exerciseId }?.let { (skill, _) ->
            a.unlockedSkills.filter { it.skillId == skill }.maxOfOrNull { it.value }
        },
    ).maxOrNull()

    private fun workout(a: Athlete, skillId: String, name: String, steps: List<PathStep>, plan: Plan, gear: GearFit, care: JointCare, now: Today): Circuit {
        val trained = steps.map { it.exercise.id }.toSet()
        val taken = mutableSetOf(now.exercise.id)
        val support = plan.support.map { variants ->
            val x = variants.map(::exercise)
            val usual = x.lastOrNull { gear.can(it) && it.level <= a.tier && it.id !in trained } ?: gear.swap(x.first(), a.tier, trained + now.exercise.id)
            val spared = care.swap(usual, a.tier, taken - usual.id)
            taken += spared.id
            gear.heavier(spared).takeIf { it.id !in trained && care.easy(it) } ?: spared
        }.filter { it.id != now.exercise.id }.distinctBy { it.id }
        return CircuitBuilder.build(
            "path-$skillId", name,
            listOf(
                BlockDraft(if (now.around) "Around the sore joint" else "Skill work, fresh and clean", BlockFormat.SETS, 5, 120, listOf(now.exercise to target(now.exercise, now.best, now.goal))),
                BlockDraft(
                    "Strength that supports it", BlockFormat.SETS, 3, 90,
                    support.map { it to target(it, best(a, it.id), usualGoal(it)) },
                ),
            ),
        )
    }

    /** About 70% of the best round, so every set stays clean. Never above the goal. Unknown: 40% of the goal. */
    internal fun target(x: Exercise, best: Int?, goal: Int): Int {
        val wanted = if (best != null) best * 0.7 else goal * 0.4
        val least = if (x.unit == MeasureUnit.SECONDS) minOf(3, goal) else 1
        return wanted.roundToInt().coerceIn(least, goal)
    }
}
