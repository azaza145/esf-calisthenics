package com.esf.calisthenics.core.domain.training

import com.esf.calisthenics.core.domain.skills.SkillPath
import com.esf.calisthenics.core.domain.skills.SkillPaths
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.BlockFormat
import com.esf.calisthenics.core.model.Circuit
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
}

/**
 * Today's session for one [focus]. [restDaysLeft] above 0 asks the athlete to wait.
 * [path] is the ladder of turns, for freestyle only.
 */
data class FocusPlan(val focus: Focus, val workout: Circuit, val restDaysLeft: Int, val path: SkillPath? = null)

/**
 * Four special sessions beside the rated circuits. Like any self-chosen circuit they earn XP and never move Elo.
 * Tendon sessions are hard holds: reviews find that the load on the tendon drives its adaptation, not the
 * type of contraction (for example PMC9474511, on leg tendons). The holds, times and rest days are our own choice.
 */
object FocusTraining {
    private const val DAY_MS = 86_400_000L

    private class Session(val name: String, val sets: Int, val rest: Int, val items: Map<Tier, List<Pair<String, Int>>>)

    private val sessions = mapOf(
        Focus.TENDONS to Session("Hard holds", 4, 90, mapOf(
            Tier.BEGINNER to listOf("pushup_hold" to 20, "dead_hang" to 20, "split_squat_hold" to 20, "calf_raise_hold" to 25),
            Tier.INTERMEDIATE to listOf("planche_lean" to 15, "flexed_arm_hang" to 15, "split_squat_hold" to 35, "calf_raise_hold" to 40),
            Tier.ADVANCED to listOf("planche_lean" to 25, "flexed_arm_hang" to 25, "ring_support_hold" to 20, "calf_raise_hold" to 45),
            Tier.LEGEND to listOf("planche_lean" to 40, "flexed_arm_hang" to 40, "ring_support_hold" to 35, "calf_raise_hold" to 45),
        )),
        Focus.EXPLOSIVE to Session("Fast and fresh", 5, 120, mapOf(
            Tier.BEGINNER to listOf("skater_jump" to 6, "incline_pushup" to 6, "jump_180" to 4),
            Tier.INTERMEDIATE to listOf("box_jump" to 5, "clap_pushup" to 4, "squat_jump" to 5),
            Tier.ADVANCED to listOf("explosive_pullup" to 4, "clap_pushup" to 6, "box_jump" to 6),
            Tier.LEGEND to listOf("clap_pullup" to 3, "superman_pushup" to 3, "box_jump" to 8),
        )),
        Focus.COORDINATION to Session("Control", 3, 45, mapOf(
            Tier.BEGINNER to listOf("single_leg_reach" to 8, "crab_toe_touch" to 10, "dead_bug" to 10, "jump_180" to 4),
            Tier.INTERMEDIATE to listOf("single_leg_reach" to 12, "sit_through" to 8, "cartwheel" to 4, "jump_360" to 3),
            Tier.ADVANCED to listOf("handstand" to 15, "sit_through" to 14, "cartwheel" to 6, "jump_360" to 5),
            Tier.LEGEND to listOf("handstand" to 30, "sit_through" to 20, "cartwheel" to 10, "jump_360" to 8),
        )),
    )

    fun plan(a: Athlete, focus: Focus, nowMillis: Long): FocusPlan {
        val path = if (focus == Focus.FREESTYLE) SkillPaths.of(a, SkillPaths.FREESTYLE, nowMillis) else null
        val quiet = BodyFit.lowImpact(a)
        val workout = path?.workout ?: sessions.getValue(focus).let { s ->
            CircuitBuilder.build(
                "focus-${focus.name.lowercase()}", focus.title,
                listOf(BlockDraft(s.name, BlockFormat.SETS, s.sets, s.rest, s.items.getValue(a.tier).mapNotNull { (id, usual) ->
                    val listed = requireNotNull(ExerciseCatalog.find(id)) { "Unknown exercise $id" }
                    val x = (if (quiet) BodyFit.withoutJump(listed) else listed) ?: return@mapNotNull null
                    x to target(usual, ExerciseProgress.stats(a, x.id).overallBest, x.unit)
                }.distinctBy { it.first.id })),
            )
        }
        val today = nowMillis / DAY_MS
        val last = a.workouts.filter { it.circuitName == workout.name }.maxOfOrNull { it.atMillis / DAY_MS }
        val left = if (last == null) 0 else (last + focus.restDays + 1 - today).toInt().coerceIn(0, focus.restDays + 1)
        return FocusPlan(focus, workout, left, path)
    }

    fun all(a: Athlete, nowMillis: Long): List<FocusPlan> = Focus.entries.map { plan(a, it, nowMillis) }

    /** 80% of the best round once there is one, between half and one and a half times the usual target. */
    internal fun target(usual: Int, best: Int?, unit: MeasureUnit): Int {
        if (best == null || best <= 0) return usual
        val least = if (unit == MeasureUnit.SECONDS) 5 else 1
        return (best * 0.8).roundToInt().coerceIn(maxOf(least, usual / 2), maxOf(least, usual * 3 / 2))
    }
}
