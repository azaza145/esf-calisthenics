package com.esf.calisthenics.core.domain.training

import com.esf.calisthenics.core.model.Domain
import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.Tier

/**
 * Progressions per movement slot. Index = tier ordinal (Beginner, Intermediate, Advanced, Legend),
 * so the same circuit template naturally gets harder exercises as the athlete moves up.
 */
object ExerciseLibrary {
    private fun ex(id: String, name: String, domain: Domain, cue: String, unit: MeasureUnit = MeasureUnit.REPS) =
        Exercise(id, name, domain, unit, cue)

    enum class Slot(val domain: Domain) {
        PUSH_MAIN(Domain.PUSH), PUSH_DIP(Domain.PUSH),
        PULL_MAIN(Domain.PULL), PULL_ALT(Domain.PULL),
        LEGS(Domain.LEGS),
        CORE_DYNAMIC(Domain.CORE), CORE_HOLD(Domain.CORE),
        CONDITIONING(Domain.ENDURANCE), CONDITIONING_ALT(Domain.ENDURANCE),
    }

    val progressions: Map<Slot, List<Exercise>> = mapOf(
        Slot.PUSH_MAIN to listOf(
            ex("incline_pushup", "Incline push-up", Domain.PUSH, "Hands on a bench, body rigid"),
            ex("pushup", "Push-up", Domain.PUSH, "Elbows ~45°, chest to fist height"),
            ex("archer_pushup", "Archer push-up", Domain.PUSH, "Shift weight fully to the bent arm"),
            ex("pseudo_planche_pushup", "Pseudo-planche push-up", Domain.PUSH, "Hands by the hips, lean far forward"),
        ),
        Slot.PUSH_DIP to listOf(
            ex("bench_dip", "Bench dip", Domain.PUSH, "Shoulders down, elbows back"),
            ex("bar_dip", "Parallel-bar dip", Domain.PUSH, "Shoulders below elbows"),
            ex("straight_bar_dip", "Straight-bar dip", Domain.PUSH, "Lean over the bar, full lockout"),
            ex("ring_dip", "Ring dip (turned out)", Domain.PUSH, "Rings turned out at the top"),
        ),
        Slot.PULL_MAIN to listOf(
            ex("australian_row", "Australian row", Domain.PULL, "Chest to bar, squeeze shoulder blades"),
            ex("pullup", "Pull-up", Domain.PULL, "Chin over bar, full hang"),
            ex("chest_to_bar", "Chest-to-bar pull-up", Domain.PULL, "Pull the bar to the sternum"),
            ex("archer_pullup", "Archer pull-up", Domain.PULL, "One arm straight, one arm pulls"),
        ),
        Slot.PULL_ALT to listOf(
            ex("negative_pullup", "Negative pull-up (5s)", Domain.PULL, "Jump up, lower for 5 seconds"),
            ex("chinup", "Chin-up", Domain.PULL, "Underhand grip, chin over bar"),
            ex("lsit_pullup", "L-sit pull-up", Domain.PULL, "Hold the L the whole rep"),
            ex("explosive_pullup", "Explosive pull-up", Domain.PULL, "Hips to bar, hands leave the bar"),
        ),
        Slot.LEGS to listOf(
            ex("air_squat", "Air squat", Domain.LEGS, "Hips below knees"),
            ex("bulgarian_split_squat", "Bulgarian split squat", Domain.LEGS, "Rear foot on bench, per leg"),
            ex("pistol_squat", "Pistol squat", Domain.LEGS, "Per leg, heel down"),
            ex("shrimp_squat", "Advanced shrimp squat", Domain.LEGS, "Rear knee touches without hands"),
        ),
        Slot.CORE_DYNAMIC to listOf(
            ex("dead_bug", "Dead bug", Domain.CORE, "Lower back flat"),
            ex("hanging_knee_raise", "Hanging knee raise", Domain.CORE, "No swing"),
            ex("toes_to_bar", "Toes-to-bar", Domain.CORE, "Straight legs, controlled"),
            ex("dragon_flag", "Dragon flag", Domain.CORE, "Only shoulders on the bench"),
        ),
        Slot.CORE_HOLD to listOf(
            ex("plank", "Plank", Domain.CORE, "Squeeze glutes", MeasureUnit.SECONDS),
            ex("hollow_hold", "Hollow body hold", Domain.CORE, "Lower back down", MeasureUnit.SECONDS),
            ex("l_sit", "L-sit", Domain.CORE, "Legs parallel to the floor", MeasureUnit.SECONDS),
            ex("v_sit", "V-sit", Domain.CORE, "Legs above horizontal", MeasureUnit.SECONDS),
        ),
        Slot.CONDITIONING to listOf(
            ex("jumping_jack", "Jumping jacks", Domain.ENDURANCE, "Stay light on your feet"),
            ex("mountain_climber", "Mountain climbers", Domain.ENDURANCE, "Count each leg"),
            ex("burpee", "Burpee", Domain.ENDURANCE, "Chest to floor"),
            ex("burpee_pullup", "Burpee pull-up", Domain.ENDURANCE, "Burpee then straight into a pull-up"),
        ),
        Slot.CONDITIONING_ALT to listOf(
            ex("high_knees", "High knees", Domain.ENDURANCE, "Knees to hip height"),
            ex("squat_jump", "Squat jump", Domain.ENDURANCE, "Soft landing"),
            ex("tuck_jump", "Tuck jump", Domain.ENDURANCE, "Knees to chest"),
            ex("muscle_up_burpee", "Burpee muscle-up", Domain.ENDURANCE, "Burpee then a bar muscle-up"),
        ),
    )

    fun exercise(slot: Slot, tier: Tier): Exercise = progressions.getValue(slot)[tier.ordinal]

    val all: List<Exercise> get() = progressions.values.flatten()
}
