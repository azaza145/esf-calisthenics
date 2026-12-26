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

/** How the athlete wants a whole workout counted, chosen once before it starts. */
enum class CountBy(val title: String, val info: String, val mode: SensorMode? = null) {
    AUTO("Best for each", "The phone picks the most reliable way for every exercise. No camera."),
    CAMERA("Camera", "Phone on the floor 2–3 m away, your whole body in the frame.", SensorMode.CAMERA),
    POCKET("Pocket", "Phone snug in a front pocket. It beeps on every rep it feels.", SensorMode.POCKET),
    TAP("Taps", "Tap the screen once per rep, or start and stop a clock for holds.", SensorMode.TAP),
    HAND("By myself", "Count in your head and set the number with + and −."),
    ;

    companion object {
        /** From a saved name. Workouts begun before there was a choice were counted by the athlete. */
        fun of(name: String?): CountBy = entries.firstOrNull { it.name == name } ?: HAND
        fun of(mode: SensorMode): CountBy? = entries.firstOrNull { it.mode == mode }
    }
}

/** What a choice means for a workout: how many exercises are counted that way, and how the others are. */
data class CountOutlook(val fits: Int, val total: Int, val others: List<SensorMode>)

/**
 * Which of the measuring modes fit an exercise of a workout. Only modes whose rules really describe the movement:
 * a mode that miscounts is worse than none, so everything else is counted by tapping (or with a plain clock).
 */
object WorkoutCounting {
    /** On the floor, face down: the phone under the face sees every rep. */
    private val FLOOR_PUSH = setOf("pushup", "wide_pushup", "diamond_pushup", "decline_pushup", "pseudo_planche_pushup", "weighted_pushup")
    private val POSE = mapOf(
        PoseExercise.PUSH_UP to FLOOR_PUSH + setOf("incline_pushup", "parallette_pushup", "ring_pushup"),
        PoseExercise.DIP to setOf("bench_dip", "bar_dip", "straight_bar_dip", "ring_dip", "weighted_dip", "weighted_ring_dip"),
        PoseExercise.PULL_UP to setOf("chinup", "pullup", "wide_pullup", "chest_to_bar", "ring_pullup", "band_pullup", "weighted_pullup", "weighted_chinup"),
        PoseExercise.SQUAT to setOf("air_squat", "pistol_squat", "assisted_pistol", "weighted_pistol"),
        PoseExercise.PLANK to setOf("plank", "weighted_plank"),
        PoseExercise.L_SIT to setOf("l_sit", "pbar_l_sit", "ring_l_sit"),
        PoseExercise.HOLLOW to setOf("hollow_hold"),
        PoseExercise.HORIZONTAL_HOLD to setOf("front_lever", "back_lever", "full_planche", "ring_planche"),
    )
    /** What the motion sensor in a pocket can follow, and how it feels each one. */
    private val POCKET = mapOf(
        PocketMove.PULL to POSE.getValue(PoseExercise.PULL_UP),
        PocketMove.DIP to setOf("bar_dip", "straight_bar_dip", "ring_dip", "weighted_dip", "weighted_ring_dip"),
        PocketMove.LEG to setOf(
            "air_squat", "pistol_squat", "assisted_pistol", "bulgarian_split_squat", "step_up",
            "weighted_pistol", "weighted_split_squat", "barbell_squat", // from the side, plates hide the shoulders: no camera
        ),
    )
    /** Held for time, but moving: there is no angle to hold. */
    private val MOVING = setOf("bear_crawl", "shadow_boxing", "sprint_in_place")
    /** "Per leg", but the legs take turns: one count is both legs. */
    private val ALTERNATING = setOf("lunge")

    fun plan(x: Exercise): CountPlan {
        val hold = x.unit == MeasureUnit.SECONDS
        val pose = POSE.entries.firstOrNull { x.id in it.value }?.key
        val pocket = POCKET.entries.firstOrNull { x.id in it.value }?.key
        val perSide = !hold && x.id !in ALTERNATING && x.cue.contains("per leg", ignoreCase = true)
        val modes = buildList {
            if (x.id in FLOOR_PUSH) add(SensorMode.TOUCH_TO_SCORE)
            if (pocket != null) add(SensorMode.POCKET)
            if (hold && !x.custom && x.id !in MOVING) add(SensorMode.HOLD_TILT)
            if (pose != null) add(SensorMode.CAMERA)
            add(SensorMode.TAP)
        }
        val base = ChallengeRules.forMovement(x.name, x.unit)
        return CountPlan(base.copy(targetPoint = x.cue, modes = modes, perSide = perSide, pocket = pocket ?: base.pocket), pose, perSide)
    }

    /** How [x] is counted when the workout is counted by [by]. Null: the athlete counts. A choice that can't judge the exercise gives way to the best mode that can. */
    fun modeFor(x: Exercise, by: CountBy, cameraReady: Boolean): SensorMode? =
        if (by == CountBy.HAND) null else startMode(plan(x), by.mode, cameraReady)

    fun outlook(exercises: List<Exercise>, by: CountBy, cameraReady: Boolean): CountOutlook {
        val all = exercises.distinctBy { it.id }
        val modes = all.mapNotNull { modeFor(it, by, cameraReady) }
        val others = if (by.mode == null) emptyList() else modes.filter { it != by.mode }
        return CountOutlook(all.size - others.size, all.size, others.distinct())
    }

    /** The mode to open with: the one used last if it fits this exercise, otherwise the first one that does. */
    fun startMode(plan: CountPlan, last: SensorMode?, cameraReady: Boolean): SensorMode =
        last?.takeIf { it in plan.modes && (it != SensorMode.CAMERA || cameraReady) }
            ?: plan.modes.first { it != SensorMode.CAMERA }
}
