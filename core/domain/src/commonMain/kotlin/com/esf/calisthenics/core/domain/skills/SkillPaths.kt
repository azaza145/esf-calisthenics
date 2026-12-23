package com.esf.calisthenics.core.domain.skills

import com.esf.calisthenics.core.domain.training.BlockDraft
import com.esf.calisthenics.core.domain.training.CircuitBuilder
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.domain.training.ExerciseProgress
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.BlockFormat
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.MeasureUnit
import kotlin.math.roundToInt

/** One step toward a skill: reach [goal] in a single round of [exercise]. */
data class PathStep(val exercise: Exercise, val goal: Int, val best: Int?, val done: Boolean)

/**
 * The way from what the athlete can do today to a skill, and today's [workout] on it.
 * [current] is null when every step is done: time to try the skill itself.
 */
data class SkillPath(val skillId: String, val steps: List<PathStep>, val workout: Circuit, val trainedToday: Boolean) {
    val current: PathStep? get() = steps.firstOrNull { !it.done }
    val progress: Float get() = steps.count { it.done }.toFloat() / steps.size
}

/**
 * A specific workout for each skill. Steps go from easy to the skill itself; a step is done when the log, a test or an
 * unlocked skill shows its goal, or a later step's goal on the way. The workout is short on purpose: a few fresh, heavy
 * sets of the current step with long rest, then two supporting moves. Like any self-chosen circuit it never moves Elo.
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
        FREESTYLE to Plan(listOf("pullup" to 6) + freestyleMoves.toList(), listOf("jump_180", "jump_360"), listOf("dead_hang", "flexed_arm_hang")),
    )

    fun name(skillId: String) = if (skillId == FREESTYLE) "Freestyle 360" else "Path to ${SkillCatalog.byId(skillId).name}"

    fun of(a: Athlete, skillId: String, nowMillis: Long): SkillPath {
        val plan = plans.getValue(skillId)
        val bests = plan.steps.map { (id, _) -> best(a, id) }
        val reached = plan.steps.indices.lastOrNull { i -> (bests[i] ?: 0) >= plan.steps[i].second } ?: -1
        val steps = plan.steps.mapIndexed { i, (id, goal) -> PathStep(exercise(id), goal, bests[i], i <= reached) }
        val name = name(skillId)
        return SkillPath(
            skillId, steps, workout(a, skillId, name, steps, plan),
            trainedToday = a.workouts.any { it.circuitName == name && it.atMillis / DAY_MS == nowMillis / DAY_MS },
        )
    }

    private fun exercise(id: String) = requireNotNull(ExerciseCatalog.find(id)) { "Unknown exercise $id" }

    /** Best single round from the log and the tests; an unlocked skill proves its own move. */
    internal fun best(a: Athlete, exerciseId: String): Int? = listOfNotNull(
        ExerciseProgress.stats(a, exerciseId).overallBest?.takeIf { it > 0 },
        plans.entries.firstOrNull { it.value.steps.last().first == exerciseId }?.let { (skill, _) ->
            a.unlockedSkills.filter { it.skillId == skill }.maxOfOrNull { it.value }
        },
    ).maxOrNull()

    private fun workout(a: Athlete, skillId: String, name: String, steps: List<PathStep>, plan: Plan): Circuit {
        val now = steps.firstOrNull { !it.done } ?: steps.last()
        val trained = steps.map { it.exercise.id }.toSet()
        val support = plan.support.map { variants ->
            val x = variants.map(::exercise)
            x.lastOrNull { it.level <= a.tier && it.id !in trained } ?: x.first()
        }.filter { it.id != now.exercise.id }
        return CircuitBuilder.build(
            "path-$skillId", name,
            listOf(
                BlockDraft("Skill work, fresh and clean", BlockFormat.SETS, 5, 120, listOf(now.exercise to target(now.exercise, now.best, now.goal))),
                BlockDraft(
                    "Strength that supports it", BlockFormat.SETS, 3, 90,
                    support.map { it to target(it, best(a, it.id), if (it.unit == MeasureUnit.SECONDS) 30 else 12) },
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
