package com.esf.calisthenics.core.domain.challenge

import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.MeasureUnit

/** How one exercise of a workout can be counted live. */
data class CountPlan(
    val rule: ChallengeRule,
    /** What the camera looks for, or null when it can't judge this movement. */
    val pose: PoseExercise?,
    /** The movement is done once per leg or arm: both sides are counted and the weaker one goes in the log. */
    val perSide: Boolean,
) {
    val modes: List<SensorMode> get() = rule.modes
}

/**
 * Which of the measuring modes fit an exercise of a workout. Only modes whose rules really describe the movement:
 * a mode that miscounts is worse than none, so everything else is counted by tapping (or with a plain clock).
 */
object WorkoutCounting {
    /** On the floor, face down: the phone under the face sees every rep. */
    private val FLOOR_PUSH = setOf("pushup", "wide_pushup", "diamond_pushup", "decline_pushup", "pseudo_planche_pushup")
    private val POSE = mapOf(
        PoseExercise.PUSH_UP to FLOOR_PUSH + setOf("incline_pushup", "parallette_pushup", "ring_pushup"),
        PoseExercise.DIP to setOf("bench_dip", "bar_dip", "straight_bar_dip", "ring_dip"),
        PoseExercise.PULL_UP to setOf("chinup", "pullup", "wide_pullup", "chest_to_bar", "ring_pullup", "band_pullup"),
        PoseExercise.SQUAT to setOf("air_squat", "pistol_squat", "assisted_pistol"),
        PoseExercise.PLANK to setOf("plank"),
        PoseExercise.L_SIT to setOf("l_sit"),
        PoseExercise.HOLLOW to setOf("hollow_hold"),
        PoseExercise.HORIZONTAL_HOLD to setOf("front_lever", "back_lever", "full_planche"),
    )
    /** Smooth up-and-down movements of the whole body, which the motion sensor in a pocket can follow. */
    private val POCKET = POSE.getValue(PoseExercise.PULL_UP) + setOf(
        "bar_dip", "straight_bar_dip", "ring_dip", "air_squat", "pistol_squat", "assisted_pistol", "bulgarian_split_squat", "step_up",
    )
    /** Held for time, but moving: there is no angle to hold. */
    private val MOVING = setOf("bear_crawl", "shadow_boxing", "sprint_in_place")
    /** "Per leg", but the legs take turns: one count is both legs. */
    private val ALTERNATING = setOf("lunge")

    fun plan(x: Exercise): CountPlan {
        val hold = x.unit == MeasureUnit.SECONDS
        val pose = POSE.entries.firstOrNull { x.id in it.value }?.key
        val perSide = !hold && x.id !in ALTERNATING && x.cue.contains("per leg", ignoreCase = true)
        val modes = buildList {
            if (x.id in FLOOR_PUSH) add(SensorMode.TOUCH_TO_SCORE)
            if (x.id in POCKET) add(SensorMode.POCKET)
            if (hold && !x.custom && x.id !in MOVING) add(SensorMode.HOLD_TILT)
            if (pose != null) add(SensorMode.CAMERA)
            add(SensorMode.TAP)
        }
        val base = ChallengeRules.forMovement(x.name, x.unit)
        return CountPlan(base.copy(targetPoint = x.cue, modes = modes, perSide = perSide), pose, perSide)
    }

    /** The mode to open with: the one used last if it fits this exercise, otherwise the first one that does. */
    fun startMode(plan: CountPlan, last: SensorMode?, cameraReady: Boolean): SensorMode =
        last?.takeIf { it in plan.modes && (it != SensorMode.CAMERA || cameraReady) }
            ?: plan.modes.first { it != SensorMode.CAMERA }
}
