package com.esf.calisthenics.core.domain.challenge

import com.esf.calisthenics.core.domain.training.Mobility
import com.esf.calisthenics.core.domain.companion.KairoSet
import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.MeasureUnit

/** How one exercise of a workout can be counted live. */
data class CountPlan(
    val rule: ChallengeRule,
    /** What the camera looks for, or null when it can't judge this movement. */
    val pose: PoseExercise?,
    /** The movement is done once per leg or arm: both sides are counted and the weaker one goes in the log. */
    val perSide: Boolean,
    /** Legs or sides that take turns: two reps come back as one movement. Only for what is counted by its rhythm. */
    val perCycle: Int = 1,
) {
    val modes: List<SensorMode> get() = rule.modes
    /** Counted, not judged. */
    fun byRhythm(mode: SensorMode) = mode == SensorMode.POCKET && rule.pocket == PocketMove.RHYTHM || mode == SensorMode.CAMERA && pose == PoseExercise.ANY
}

/** How the athlete wants a whole workout counted, chosen once before it starts. */
enum class CountBy(val title: String, val info: String, val mode: SensorMode? = null) {
    AUTO("Best for each", "The phone picks the most reliable way for every exercise. No camera."),
    CAMERA("Camera", "Phone on the floor 2–3 m away, your whole body in the frame.", SensorMode.CAMERA),
    POCKET("Pocket", "Phone snug in a front pocket. It beeps as it counts.", SensorMode.POCKET),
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
 * Which of the measuring modes fit an exercise of a workout. First the modes whose rules really describe the movement. Then, for what has
 * no rules, the pocket and the camera count by rhythm where that was shown to work, and say that they can be one off ([CountTrust]).
 * A mode that miscounts is worse than none, so everything else is counted by tapping (or with a plain clock).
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
    /**
     * Counted in the pocket by its rhythm, give or take one. A movement is here when the body of the app, doing it with a phone on its thigh,
     * is counted right in at least 15 of 16 tries, and shakes the phone about as much as a push-up does. V37RhythmTest does those tries again.
     * Not here, though they would count: whatever turns upside down or lets go of the bar, because the phone would fly out of the pocket.
     */
    private val POCKET_RHYTHM = setOf(
        "pushup", "wide_pushup", "diamond_pushup", "pseudo_planche_pushup", "one_arm_pushup", "parallette_pushup", "sphinx_pushup", "weighted_pushup",
        "ring_pushup", "bulgarian_pushup", "bench_dip",
        "australian_row", "ring_row", "pbar_row", "table_row", "weighted_row", "ring_curl", "ring_fly", "front_lever_raise",
        "lunge", "glute_bridge", "box_jump", "squat_jump", "jumping_pistol", "dragon_pistol", "box_pistol", "ring_pistol", "single_leg_reach",
        "nordic_curl", "reverse_nordic", "sissy_squat", "natural_leg_extension",
        "lying_leg_raise", "weighted_leg_raise", "v_up", "hanging_knee_raise", "hanging_leg_raise", "pbar_knee_raise", "wall_bar_leg_raise", "toes_to_bar",
        "windshield_wiper", "ab_wheel", "dragon_flag", "compression_lift",
        "jumping_jack", // the body of the app hardly shakes in it, but 67 of 77 sets of real people were right
    )
    /**
     * What the camera can't count by its rhythm: too small to see from 3 m, too slow or too fast to come back in time, or with one side
     * so like the other that it can't tell one rep from two.
     */
    private val UNSEEN = setOf(
        "calf_raise", "single_leg_calf_raise", "weighted_calf_raise", "tibialis_raise", "jump_rope", "russian_twist", "high_knees", "mountain_climber",
        "step_jack", "bar_walk", "handstand_walk", "negative_pullup", "one_arm_chin_negative", "ring_archer_pushup", "ring_archer_pullup",
        "bar_muscle_up", "ring_strict_muscle_up", "one_arm_muscle_up", "step_back_burpee",
        "barbell_squat", // plates hide the shoulders
        // Slow and loose on purpose (Mobility): there is no rep to judge.
        "wrist_rock", "rock_back", "dog_to_plank", "squat_to_stand", "leg_swing", "hip_hinge", "arm_sweep",
    )
    /** Held for time, but moving: there is no angle to hold. */
    private val MOVING = setOf("bear_crawl", "shadow_boxing", "sprint_in_place")
    /** "Per leg", but the legs take turns: one count is both legs. */
    private val ALTERNATING = setOf("lunge")

    fun plan(x: Exercise): CountPlan {
        val hold = x.unit == MeasureUnit.SECONDS
        val judged = POSE.entries.firstOrNull { x.id in it.value }?.key
        // An exercise the athlete made has no table to be in. What it is, the camera needn't know.
        val pose = judged ?: PoseExercise.ANY.takeIf { !hold && x.id !in UNSEEN }
        val felt = POCKET.entries.firstOrNull { x.id in it.value }?.key
        val pocket = felt ?: PocketMove.RHYTHM.takeIf { x.id in POCKET_RHYTHM }
        val perSide = !hold && x.id !in ALTERNATING && x.cue.contains("per leg", ignoreCase = true)
        val modes = buildList {
            if (x.id in FLOOR_PUSH) add(SensorMode.TOUCH_TO_SCORE)
            if (felt != null) add(SensorMode.POCKET)
            if (hold && !x.custom && x.id !in MOVING && !Mobility.has(x.id)) add(SensorMode.HOLD_TILT)
            if (judged != null) add(SensorMode.CAMERA)
            add(SensorMode.TAP)
            // After the taps, which are surer than a count that can be one off.
            if (pocket == PocketMove.RHYTHM) add(SensorMode.POCKET)
            if (pose == PoseExercise.ANY) add(SensorMode.CAMERA)
        }
        val base = ChallengeRules.forMovement(x.name, x.unit)
        return CountPlan(base.copy(targetPoint = x.cue, modes = modes, perSide = perSide, pocket = pocket ?: base.pocket), pose, perSide, if (x.id in KairoSet.BOTH_SIDES) 2 else 1)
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
