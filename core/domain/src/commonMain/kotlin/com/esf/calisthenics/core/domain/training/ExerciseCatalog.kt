package com.esf.calisthenics.core.domain.training

import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Domain
import com.esf.calisthenics.core.model.Equipment
import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.Muscle as M

/** Search and filters over the library. Null = any. */
data class ExerciseFilter(
    val query: String = "",
    val domain: Domain? = null,
    val equipment: Equipment? = null,
    val level: Tier? = null,
    val muscle: M? = null,
    val skillsOnly: Boolean = false,
    val customOnly: Boolean = false,
)

/**
 * The full classified exercise library: every move the circuit generator uses (same ids, so progress
 * carries over) plus a wide range of progressions, skills and conditioning moves.
 */
object ExerciseCatalog {
    private fun e(
        id: String, name: String, domain: Domain, level: Tier, equipment: Equipment, muscles: List<M>, cue: String,
        unit: MeasureUnit = MeasureUnit.REPS, skill: Boolean = false,
    ) = Exercise(id, name, domain, unit, cue, equipment, level, muscles, skill)

    val builtIn: List<Exercise> = listOf(
        e("incline_pushup", "Incline push-up", Domain.PUSH, Tier.BEGINNER, Equipment.BENCH, listOf(M.CHEST, M.TRICEPS), "Hands on a bench, body rigid"),
        e("knee_pushup", "Knee push-up", Domain.PUSH, Tier.BEGINNER, Equipment.NONE, listOf(M.CHEST, M.TRICEPS), "Straight line from knees to head"),
        e("wall_pushup", "Wall push-up", Domain.PUSH, Tier.BEGINNER, Equipment.WALL, listOf(M.CHEST, M.TRICEPS), "Lean in, elbows ~45°"),
        e("pushup", "Push-up", Domain.PUSH, Tier.BEGINNER, Equipment.NONE, listOf(M.CHEST, M.TRICEPS, M.SHOULDERS), "Elbows ~45°, chest to fist height"),
        e("wide_pushup", "Wide push-up", Domain.PUSH, Tier.BEGINNER, Equipment.NONE, listOf(M.CHEST), "Hands wider than shoulders"),
        e("diamond_pushup", "Diamond push-up", Domain.PUSH, Tier.INTERMEDIATE, Equipment.NONE, listOf(M.TRICEPS, M.CHEST), "Thumbs and index fingers touch"),
        e("decline_pushup", "Decline push-up", Domain.PUSH, Tier.INTERMEDIATE, Equipment.BENCH, listOf(M.CHEST, M.SHOULDERS), "Feet on a bench, body rigid"),
        e("pike_pushup", "Pike push-up", Domain.PUSH, Tier.INTERMEDIATE, Equipment.NONE, listOf(M.SHOULDERS, M.TRICEPS), "Hips high, head to the floor in front of hands"),
        e("elevated_pike_pushup", "Elevated pike push-up", Domain.PUSH, Tier.INTERMEDIATE, Equipment.BENCH, listOf(M.SHOULDERS, M.TRICEPS), "Feet on a box, hips over shoulders"),
        e("archer_pushup", "Archer push-up", Domain.PUSH, Tier.INTERMEDIATE, Equipment.NONE, listOf(M.CHEST, M.TRICEPS), "Shift weight fully to the bent arm"),
        e("clap_pushup", "Clap push-up", Domain.PUSH, Tier.INTERMEDIATE, Equipment.NONE, listOf(M.CHEST, M.TRICEPS), "Explode, clap, land soft"),
        e("typewriter_pushup", "Typewriter push-up", Domain.PUSH, Tier.ADVANCED, Equipment.NONE, listOf(M.CHEST, M.TRICEPS), "Slide side to side at the bottom"),
        e("pseudo_planche_pushup", "Pseudo-planche push-up", Domain.PUSH, Tier.ADVANCED, Equipment.NONE, listOf(M.CHEST, M.SHOULDERS), "Hands by the hips, lean far forward"),
        e("one_arm_pushup", "One-arm push-up", Domain.PUSH, Tier.ADVANCED, Equipment.NONE, listOf(M.CHEST, M.TRICEPS, M.ABS), "Feet wide, hips square"),
        e("superman_pushup", "Superman push-up", Domain.PUSH, Tier.LEGEND, Equipment.NONE, listOf(M.CHEST, M.SHOULDERS), "Push off, arms and legs leave the floor"),
        e("wall_hspu", "Wall handstand push-up", Domain.PUSH, Tier.ADVANCED, Equipment.WALL, listOf(M.SHOULDERS, M.TRICEPS), "Head to a pad, full lockout"),
        e("freestanding_hspu", "Freestanding handstand push-up", Domain.PUSH, Tier.LEGEND, Equipment.NONE, listOf(M.SHOULDERS, M.TRICEPS), "Balance on the way down and up"),
        e("deficit_hspu", "Deficit handstand push-up", Domain.PUSH, Tier.LEGEND, Equipment.PARALLETTES, listOf(M.SHOULDERS, M.TRICEPS), "Head below the hands"),
        e("parallette_pushup", "Parallette push-up", Domain.PUSH, Tier.INTERMEDIATE, Equipment.PARALLETTES, listOf(M.CHEST, M.TRICEPS), "Deep range below the hands"),
        e("tuck_planche_pushup", "Tuck planche push-up", Domain.PUSH, Tier.LEGEND, Equipment.PARALLETTES, listOf(M.SHOULDERS, M.CHEST), "Knees tucked, feet off the floor"),
        e("bench_dip", "Bench dip", Domain.PUSH, Tier.BEGINNER, Equipment.BENCH, listOf(M.TRICEPS), "Shoulders down, elbows back"),
        e("bar_dip", "Parallel-bar dip", Domain.PUSH, Tier.INTERMEDIATE, Equipment.DIP_BARS, listOf(M.TRICEPS, M.CHEST), "Shoulders below elbows"),
        e("straight_bar_dip", "Straight-bar dip", Domain.PUSH, Tier.ADVANCED, Equipment.BAR, listOf(M.TRICEPS, M.CHEST), "Lean over the bar, full lockout"),
        e("ring_dip", "Ring dip (turned out)", Domain.PUSH, Tier.ADVANCED, Equipment.RINGS, listOf(M.TRICEPS, M.CHEST), "Rings turned out at the top"),
        e("korean_dip", "Korean dip", Domain.PUSH, Tier.LEGEND, Equipment.BAR, listOf(M.SHOULDERS, M.TRICEPS), "Bar behind you, shoulders open"),
        e("russian_dip", "Russian dip", Domain.PUSH, Tier.LEGEND, Equipment.DIP_BARS, listOf(M.TRICEPS, M.SHOULDERS), "Drop to the forearms and back up"),
        e("impossible_dip", "Impossible dip", Domain.PUSH, Tier.LEGEND, Equipment.DIP_BARS, listOf(M.TRICEPS), "Forearms on the bars, press up"),
        e("ring_pushup", "Ring push-up", Domain.PUSH, Tier.INTERMEDIATE, Equipment.RINGS, listOf(M.CHEST, M.TRICEPS), "Rings close to the floor, turn out at the top"),
        e("support_hold", "Support hold", Domain.PUSH, Tier.BEGINNER, Equipment.DIP_BARS, listOf(M.TRICEPS, M.SHOULDERS), "Locked arms, shoulders down", MeasureUnit.SECONDS),
        e("ring_support_hold", "Ring support hold (RTO)", Domain.PUSH, Tier.INTERMEDIATE, Equipment.RINGS, listOf(M.TRICEPS, M.SHOULDERS), "Rings turned out", MeasureUnit.SECONDS),
        e("dead_hang", "Dead hang", Domain.PULL, Tier.BEGINNER, Equipment.BAR, listOf(M.FOREARMS, M.BACK), "Relax the shoulders, grip hard", MeasureUnit.SECONDS),
        e("scapula_pullup", "Scapula pull-up", Domain.PULL, Tier.BEGINNER, Equipment.BAR, listOf(M.BACK), "Straight arms, pull shoulders down"),
        e("australian_row", "Australian row", Domain.PULL, Tier.BEGINNER, Equipment.BAR, listOf(M.BACK, M.BICEPS), "Chest to bar, squeeze shoulder blades"),
        e("ring_row", "Ring row", Domain.PULL, Tier.BEGINNER, Equipment.RINGS, listOf(M.BACK, M.BICEPS), "Body rigid, rings to the ribs"),
        e("band_pullup", "Band-assisted pull-up", Domain.PULL, Tier.BEGINNER, Equipment.BAR, listOf(M.BACK, M.BICEPS), "Full range, band under the knee").copy(alsoNeeds = listOf(Equipment.BAND)),
        e("negative_pullup", "Negative pull-up (5s)", Domain.PULL, Tier.BEGINNER, Equipment.BAR, listOf(M.BACK, M.BICEPS), "Jump up, lower for 5 seconds"),
        e("chinup", "Chin-up", Domain.PULL, Tier.INTERMEDIATE, Equipment.BAR, listOf(M.BICEPS, M.BACK), "Underhand grip, chin over bar"),
        e("pullup", "Pull-up", Domain.PULL, Tier.INTERMEDIATE, Equipment.BAR, listOf(M.BACK, M.BICEPS), "Chin over bar, full hang"),
        e("wide_pullup", "Wide pull-up", Domain.PULL, Tier.INTERMEDIATE, Equipment.BAR, listOf(M.BACK), "Hands 1.5× shoulder width"),
        e("commando_pullup", "Commando pull-up", Domain.PULL, Tier.INTERMEDIATE, Equipment.BAR, listOf(M.BACK, M.BICEPS), "Head to alternate sides of the bar"),
        e("chest_to_bar", "Chest-to-bar pull-up", Domain.PULL, Tier.ADVANCED, Equipment.BAR, listOf(M.BACK, M.BICEPS), "Pull the bar to the sternum"),
        e("lsit_pullup", "L-sit pull-up", Domain.PULL, Tier.ADVANCED, Equipment.BAR, listOf(M.BACK, M.ABS), "Hold the L the whole rep"),
        e("archer_pullup", "Archer pull-up", Domain.PULL, Tier.ADVANCED, Equipment.BAR, listOf(M.BACK, M.BICEPS), "One arm straight, one arm pulls"),
        e("typewriter_pullup", "Typewriter pull-up", Domain.PULL, Tier.ADVANCED, Equipment.BAR, listOf(M.BACK, M.BICEPS), "Slide along the bar at the top"),
        e("explosive_pullup", "Explosive pull-up", Domain.PULL, Tier.ADVANCED, Equipment.BAR, listOf(M.BACK), "Hips to bar, hands leave the bar"),
        e("clap_pullup", "Clap pull-up", Domain.PULL, Tier.LEGEND, Equipment.BAR, listOf(M.BACK), "Release, clap, catch"),
        e("one_arm_chin_negative", "One-arm chin-up negative", Domain.PULL, Tier.ADVANCED, Equipment.BAR, listOf(M.BICEPS, M.BACK), "Lower slowly on one arm"),
        e("one_arm_pullup", "One-arm pull-up", Domain.PULL, Tier.LEGEND, Equipment.BAR, listOf(M.BACK, M.BICEPS, M.FOREARMS), "Dead hang to chin over bar on one arm"),
        e("ring_pullup", "Ring pull-up", Domain.PULL, Tier.INTERMEDIATE, Equipment.RINGS, listOf(M.BACK, M.BICEPS), "Rings rotate freely"),
        e("bar_muscle_up", "Bar muscle-up", Domain.PULL, Tier.ADVANCED, Equipment.BAR, listOf(M.BACK, M.TRICEPS, M.CHEST), "Pull to the hips, turn over the bar"),
        e("ring_muscle_up", "Ring muscle-up", Domain.PULL, Tier.ADVANCED, Equipment.RINGS, listOf(M.BACK, M.TRICEPS, M.CHEST), "False grip, fast transition"),
        e("strict_muscle_up", "Strict muscle-up", Domain.PULL, Tier.LEGEND, Equipment.BAR, listOf(M.BACK, M.TRICEPS), "No kip, slow transition"),
        e("front_lever_row", "Tuck front lever row", Domain.PULL, Tier.ADVANCED, Equipment.BAR, listOf(M.BACK, M.ABS), "Hold the tuck, pull hips to bar"),
        e("skin_the_cat", "Skin the cat", Domain.PULL, Tier.INTERMEDIATE, Equipment.BAR, listOf(M.SHOULDERS, M.BACK), "Slow rotation through German hang"),
        e("towel_hang", "Towel hang", Domain.PULL, Tier.INTERMEDIATE, Equipment.BAR, listOf(M.FOREARMS), "Two towels, crush grip", MeasureUnit.SECONDS),
        e("flexed_arm_hang", "Flexed-arm hang", Domain.PULL, Tier.BEGINNER, Equipment.BAR, listOf(M.BICEPS, M.BACK), "Chin over the bar, hold", MeasureUnit.SECONDS),
        e("air_squat", "Air squat", Domain.LEGS, Tier.BEGINNER, Equipment.NONE, listOf(M.QUADS, M.GLUTES), "Hips below knees"),
        e("wall_sit", "Wall sit", Domain.LEGS, Tier.BEGINNER, Equipment.WALL, listOf(M.QUADS), "Thighs parallel to the floor", MeasureUnit.SECONDS),
        e("lunge", "Walking lunge", Domain.LEGS, Tier.BEGINNER, Equipment.NONE, listOf(M.QUADS, M.GLUTES), "Back knee kisses the floor, per leg"),
        e("reverse_lunge", "Reverse lunge", Domain.LEGS, Tier.BEGINNER, Equipment.NONE, listOf(M.QUADS, M.GLUTES), "Step back, front shin vertical"),
        e("glute_bridge", "Glute bridge", Domain.LEGS, Tier.BEGINNER, Equipment.NONE, listOf(M.GLUTES, M.HAMSTRINGS), "Squeeze at the top"),
        e("calf_raise", "Calf raise", Domain.LEGS, Tier.BEGINNER, Equipment.NONE, listOf(M.CALVES), "Full range, pause at the top"),
        e("step_up", "Step-up", Domain.LEGS, Tier.BEGINNER, Equipment.BENCH, listOf(M.QUADS, M.GLUTES), "Drive through the front heel, per leg"),
        e("cossack_squat", "Cossack squat", Domain.LEGS, Tier.INTERMEDIATE, Equipment.NONE, listOf(M.QUADS, M.GLUTES), "Side to side, straight leg toes up"),
        e("bulgarian_split_squat", "Bulgarian split squat", Domain.LEGS, Tier.INTERMEDIATE, Equipment.BENCH, listOf(M.QUADS, M.GLUTES), "Rear foot on bench, per leg"),
        e("single_leg_glute_bridge", "Single-leg glute bridge", Domain.LEGS, Tier.INTERMEDIATE, Equipment.NONE, listOf(M.GLUTES, M.HAMSTRINGS), "Hips level, per leg"),
        e("single_leg_calf_raise", "Single-leg calf raise", Domain.LEGS, Tier.INTERMEDIATE, Equipment.NONE, listOf(M.CALVES), "Full range, per leg"),
        e("jump_lunge", "Jumping lunge", Domain.LEGS, Tier.INTERMEDIATE, Equipment.NONE, listOf(M.QUADS, M.GLUTES), "Switch legs in the air"),
        e("box_jump", "Box jump", Domain.LEGS, Tier.INTERMEDIATE, Equipment.BENCH, listOf(M.QUADS, M.GLUTES, M.CALVES), "Land soft, step down"),
        e("assisted_pistol", "Assisted pistol squat", Domain.LEGS, Tier.INTERMEDIATE, Equipment.NONE, listOf(M.QUADS, M.GLUTES), "Hold a post, per leg"),
        e("pistol_squat", "Pistol squat", Domain.LEGS, Tier.ADVANCED, Equipment.NONE, listOf(M.QUADS, M.GLUTES), "Per leg, heel down"),
        e("shrimp_squat", "Advanced shrimp squat", Domain.LEGS, Tier.ADVANCED, Equipment.NONE, listOf(M.QUADS, M.GLUTES), "Rear knee touches without hands"),
        e("nordic_curl", "Nordic curl", Domain.LEGS, Tier.ADVANCED, Equipment.NONE, listOf(M.HAMSTRINGS), "Feet anchored, lower slowly"),
        e("sissy_squat", "Sissy squat", Domain.LEGS, Tier.ADVANCED, Equipment.NONE, listOf(M.QUADS), "Knees forward, hips straight"),
        e("dragon_pistol", "Dragon pistol squat", Domain.LEGS, Tier.LEGEND, Equipment.NONE, listOf(M.QUADS, M.GLUTES), "Free leg crosses behind the standing leg"),
        e("jumping_pistol", "Jumping pistol squat", Domain.LEGS, Tier.LEGEND, Equipment.NONE, listOf(M.QUADS, M.GLUTES, M.CALVES), "Explode off one leg"),
        e("natural_leg_extension", "Natural leg extension", Domain.LEGS, Tier.LEGEND, Equipment.NONE, listOf(M.QUADS), "Kneel, lean back, hips straight"),
        e("dead_bug", "Dead bug", Domain.CORE, Tier.BEGINNER, Equipment.NONE, listOf(M.ABS), "Lower back flat"),
        e("crunch", "Crunch", Domain.CORE, Tier.BEGINNER, Equipment.NONE, listOf(M.ABS), "Shoulder blades off the floor"),
        e("lying_leg_raise", "Lying leg raise", Domain.CORE, Tier.BEGINNER, Equipment.NONE, listOf(M.ABS), "Lower back stays down"),
        e("bicycle_crunch", "Bicycle crunch", Domain.CORE, Tier.BEGINNER, Equipment.NONE, listOf(M.ABS, M.OBLIQUES), "Elbow to opposite knee"),
        e("russian_twist", "Russian twist", Domain.CORE, Tier.BEGINNER, Equipment.NONE, listOf(M.OBLIQUES), "Feet up, rotate the chest"),
        e("superman_hold", "Superman hold", Domain.CORE, Tier.BEGINNER, Equipment.NONE, listOf(M.LOWER_BACK, M.GLUTES), "Arms and legs off the floor", MeasureUnit.SECONDS),
        e("plank", "Plank", Domain.CORE, Tier.BEGINNER, Equipment.NONE, listOf(M.ABS), "Squeeze glutes", MeasureUnit.SECONDS),
        e("side_plank", "Side plank", Domain.CORE, Tier.BEGINNER, Equipment.NONE, listOf(M.OBLIQUES), "Hips high, per side", MeasureUnit.SECONDS),
        e("hollow_hold", "Hollow body hold", Domain.CORE, Tier.INTERMEDIATE, Equipment.NONE, listOf(M.ABS), "Lower back down", MeasureUnit.SECONDS),
        e("arch_hold", "Arch hold", Domain.CORE, Tier.INTERMEDIATE, Equipment.NONE, listOf(M.LOWER_BACK), "Chest and legs up", MeasureUnit.SECONDS),
        e("hollow_rock", "Hollow rock", Domain.CORE, Tier.INTERMEDIATE, Equipment.NONE, listOf(M.ABS), "Keep the banana shape"),
        e("v_up", "V-up", Domain.CORE, Tier.INTERMEDIATE, Equipment.NONE, listOf(M.ABS), "Hands meet toes at the top"),
        e("hanging_knee_raise", "Hanging knee raise", Domain.CORE, Tier.INTERMEDIATE, Equipment.BAR, listOf(M.ABS), "No swing"),
        e("hanging_leg_raise", "Hanging leg raise", Domain.CORE, Tier.INTERMEDIATE, Equipment.BAR, listOf(M.ABS), "Straight legs to horizontal"),
        e("toes_to_bar", "Toes-to-bar", Domain.CORE, Tier.ADVANCED, Equipment.BAR, listOf(M.ABS), "Straight legs, controlled"),
        e("windshield_wiper", "Windshield wiper", Domain.CORE, Tier.ADVANCED, Equipment.BAR, listOf(M.OBLIQUES, M.ABS), "Toes up, rotate side to side"),
        e("ab_wheel", "Ab wheel rollout", Domain.CORE, Tier.INTERMEDIATE, Equipment.AB_WHEEL, listOf(M.ABS), "Hips follow, back neutral"),
        e("dragon_flag", "Dragon flag", Domain.CORE, Tier.ADVANCED, Equipment.BENCH, listOf(M.ABS), "Only shoulders on the bench"),
        e("dragon_flag_hold", "Dragon flag hold", Domain.CORE, Tier.LEGEND, Equipment.BENCH, listOf(M.ABS), "Body straight, hold low", MeasureUnit.SECONDS),
        e("tuck_l_sit", "Tuck L-sit", Domain.CORE, Tier.BEGINNER, Equipment.PARALLETTES, listOf(M.ABS), "Knees to chest, hips up", MeasureUnit.SECONDS),
        e("l_sit", "L-sit", Domain.CORE, Tier.INTERMEDIATE, Equipment.PARALLETTES, listOf(M.ABS), "Legs parallel to the floor", MeasureUnit.SECONDS),
        e("v_sit", "V-sit", Domain.CORE, Tier.ADVANCED, Equipment.PARALLETTES, listOf(M.ABS), "Legs above horizontal", MeasureUnit.SECONDS, skill = true),
        e("manna", "Manna", Domain.CORE, Tier.LEGEND, Equipment.PARALLETTES, listOf(M.ABS, M.SHOULDERS), "Hips past the hands, legs up", MeasureUnit.SECONDS, skill = true),
        e("human_flag_tuck", "Tuck human flag", Domain.CORE, Tier.ADVANCED, Equipment.POLE, listOf(M.OBLIQUES, M.SHOULDERS), "Bottom arm pushes, top arm pulls", MeasureUnit.SECONDS, skill = true),
        e("human_flag", "Human flag", Domain.CORE, Tier.LEGEND, Equipment.POLE, listOf(M.OBLIQUES, M.SHOULDERS), "Body horizontal on a vertical pole", MeasureUnit.SECONDS, skill = true),
        e("crow_pose", "Crow pose", Domain.PUSH, Tier.BEGINNER, Equipment.NONE, listOf(M.SHOULDERS, M.ABS), "Knees on the triceps, lean forward", MeasureUnit.SECONDS, skill = true),
        e("frog_stand", "Frog stand", Domain.PUSH, Tier.BEGINNER, Equipment.NONE, listOf(M.SHOULDERS), "Elbows bent, knees on elbows", MeasureUnit.SECONDS, skill = true),
        e("wall_handstand", "Wall handstand", Domain.PUSH, Tier.BEGINNER, Equipment.WALL, listOf(M.SHOULDERS), "Chest to the wall, straight line", MeasureUnit.SECONDS, skill = true),
        e("handstand", "Freestanding handstand", Domain.PUSH, Tier.INTERMEDIATE, Equipment.NONE, listOf(M.SHOULDERS), "Fingers balance, body stacked", MeasureUnit.SECONDS, skill = true),
        e("one_arm_handstand", "One-arm handstand", Domain.PUSH, Tier.LEGEND, Equipment.NONE, listOf(M.SHOULDERS), "Shift slowly to one arm", MeasureUnit.SECONDS, skill = true),
        e("elbow_lever", "Elbow lever", Domain.PUSH, Tier.INTERMEDIATE, Equipment.NONE, listOf(M.ABS, M.SHOULDERS), "Elbows in the hips, body horizontal", MeasureUnit.SECONDS, skill = true),
        e("tuck_planche", "Tuck planche", Domain.PUSH, Tier.ADVANCED, Equipment.PARALLETTES, listOf(M.SHOULDERS, M.CHEST), "Protract, lean, knees in", MeasureUnit.SECONDS, skill = true),
        e("adv_tuck_planche", "Advanced tuck planche", Domain.PUSH, Tier.ADVANCED, Equipment.PARALLETTES, listOf(M.SHOULDERS, M.CHEST), "Flat back, knees away from chest", MeasureUnit.SECONDS, skill = true),
        e("straddle_planche", "Straddle planche", Domain.PUSH, Tier.LEGEND, Equipment.PARALLETTES, listOf(M.SHOULDERS, M.CHEST), "Legs wide, hips level", MeasureUnit.SECONDS, skill = true),
        e("full_planche", "Full planche", Domain.PUSH, Tier.LEGEND, Equipment.PARALLETTES, listOf(M.SHOULDERS, M.CHEST, M.ABS), "Body straight and horizontal", MeasureUnit.SECONDS, skill = true),
        e("maltese", "Maltese", Domain.PUSH, Tier.LEGEND, Equipment.RINGS, listOf(M.SHOULDERS, M.CHEST), "Arms wide, body just above the floor", MeasureUnit.SECONDS, skill = true),
        e("tuck_front_lever", "Tuck front lever", Domain.PULL, Tier.INTERMEDIATE, Equipment.BAR, listOf(M.BACK, M.ABS), "Straight arms, back flat", MeasureUnit.SECONDS, skill = true),
        e("adv_tuck_front_lever", "Advanced tuck front lever", Domain.PULL, Tier.ADVANCED, Equipment.BAR, listOf(M.BACK, M.ABS), "Flat back, knees out", MeasureUnit.SECONDS, skill = true),
        e("straddle_front_lever", "Straddle front lever", Domain.PULL, Tier.ADVANCED, Equipment.BAR, listOf(M.BACK, M.ABS), "Legs wide, hips up", MeasureUnit.SECONDS, skill = true),
        e("front_lever", "Front lever", Domain.PULL, Tier.LEGEND, Equipment.BAR, listOf(M.BACK, M.ABS), "Body straight and horizontal", MeasureUnit.SECONDS, skill = true),
        e("back_lever_tuck", "Tuck back lever", Domain.PULL, Tier.INTERMEDIATE, Equipment.RINGS, listOf(M.SHOULDERS, M.BACK), "Face down, straight arms", MeasureUnit.SECONDS, skill = true),
        e("back_lever", "Back lever", Domain.PULL, Tier.ADVANCED, Equipment.RINGS, listOf(M.SHOULDERS, M.BACK), "Body straight, face down", MeasureUnit.SECONDS, skill = true),
        e("german_hang", "German hang", Domain.PULL, Tier.BEGINNER, Equipment.RINGS, listOf(M.SHOULDERS), "Relax into the stretch", MeasureUnit.SECONDS, skill = true),
        e("iron_cross", "Iron cross", Domain.PULL, Tier.LEGEND, Equipment.RINGS, listOf(M.SHOULDERS, M.CHEST, M.BACK), "Arms straight out, rings by the hands", MeasureUnit.SECONDS, skill = true),
        e("jumping_jack", "Jumping jacks", Domain.ENDURANCE, Tier.BEGINNER, Equipment.NONE, listOf(M.FULL_BODY), "Stay light on your feet"),
        e("high_knees", "High knees", Domain.ENDURANCE, Tier.BEGINNER, Equipment.NONE, listOf(M.FULL_BODY), "Knees to hip height"),
        e("butt_kicks", "Butt kicks", Domain.ENDURANCE, Tier.BEGINNER, Equipment.NONE, listOf(M.HAMSTRINGS), "Heels to glutes"),
        e("mountain_climber", "Mountain climbers", Domain.ENDURANCE, Tier.BEGINNER, Equipment.NONE, listOf(M.FULL_BODY), "Count each leg"),
        e("skater_jump", "Skater jumps", Domain.ENDURANCE, Tier.BEGINNER, Equipment.NONE, listOf(M.GLUTES, M.QUADS), "Side to side, stick the landing"),
        e("bear_crawl", "Bear crawl", Domain.ENDURANCE, Tier.BEGINNER, Equipment.NONE, listOf(M.FULL_BODY), "Knees just off the floor", MeasureUnit.SECONDS),
        e("squat_jump", "Squat jump", Domain.ENDURANCE, Tier.INTERMEDIATE, Equipment.NONE, listOf(M.QUADS, M.GLUTES), "Soft landing"),
        e("burpee", "Burpee", Domain.ENDURANCE, Tier.INTERMEDIATE, Equipment.NONE, listOf(M.FULL_BODY), "Chest to floor"),
        e("star_jump", "Star jump", Domain.ENDURANCE, Tier.INTERMEDIATE, Equipment.NONE, listOf(M.FULL_BODY), "Arms and legs wide in the air"),
        e("plank_jack", "Plank jacks", Domain.ENDURANCE, Tier.INTERMEDIATE, Equipment.NONE, listOf(M.ABS, M.FULL_BODY), "Hips steady"),
        e("sprawl", "Sprawl", Domain.ENDURANCE, Tier.INTERMEDIATE, Equipment.NONE, listOf(M.FULL_BODY), "Hips to the floor, back up fast"),
        e("tuck_jump", "Tuck jump", Domain.ENDURANCE, Tier.ADVANCED, Equipment.NONE, listOf(M.QUADS, M.ABS), "Knees to chest"),
        e("burpee_pullup", "Burpee pull-up", Domain.ENDURANCE, Tier.ADVANCED, Equipment.BAR, listOf(M.FULL_BODY), "Burpee then straight into a pull-up"),
        e("burpee_box_jump", "Burpee box jump", Domain.ENDURANCE, Tier.ADVANCED, Equipment.BENCH, listOf(M.FULL_BODY), "Burpee then jump onto the box"),
        e("devil_press_bw", "Burpee broad jump", Domain.ENDURANCE, Tier.ADVANCED, Equipment.NONE, listOf(M.FULL_BODY), "Burpee then jump forward"),
        e("muscle_up_burpee", "Burpee muscle-up", Domain.ENDURANCE, Tier.LEGEND, Equipment.BAR, listOf(M.FULL_BODY), "Burpee then a bar muscle-up"),
        e("step_jack", "Step jacks", Domain.ENDURANCE, Tier.BEGINNER, Equipment.NONE, listOf(M.FULL_BODY), "One foot out at a time, no jump"),
        e("march_in_place", "March in place", Domain.ENDURANCE, Tier.BEGINNER, Equipment.NONE, listOf(M.FULL_BODY), "Knees to hip height, count each leg"),
        e("step_back_burpee", "Step-back burpee", Domain.ENDURANCE, Tier.INTERMEDIATE, Equipment.NONE, listOf(M.FULL_BODY), "Step back, chest to floor, step in, stand tall"),
        e("shadow_boxing", "Shadow boxing", Domain.ENDURANCE, Tier.BEGINNER, Equipment.NONE, listOf(M.SHOULDERS, M.FULL_BODY), "Guard up, keep moving", MeasureUnit.SECONDS),
        e("jump_rope", "Jump rope", Domain.ENDURANCE, Tier.BEGINNER, Equipment.JUMP_ROPE, listOf(M.CALVES, M.FULL_BODY), "Small jumps, wrists turn the rope"),
        e("sprint_in_place", "Sprint in place", Domain.ENDURANCE, Tier.INTERMEDIATE, Equipment.NONE, listOf(M.FULL_BODY), "Max pace, arms drive", MeasureUnit.SECONDS),
        // Tendon holds
        e("pushup_hold", "Half push-up hold", Domain.PUSH, Tier.BEGINNER, Equipment.NONE, listOf(M.CHEST, M.TRICEPS), "Stop halfway down and stay there", MeasureUnit.SECONDS),
        e("planche_lean", "Planche lean", Domain.PUSH, Tier.INTERMEDIATE, Equipment.NONE, listOf(M.SHOULDERS, M.CHEST), "Arms locked, shoulders in front of your hands", MeasureUnit.SECONDS),
        e("split_squat_hold", "Split squat hold", Domain.LEGS, Tier.BEGINNER, Equipment.NONE, listOf(M.QUADS, M.GLUTES), "Stay low, change legs every set", MeasureUnit.SECONDS),
        e("calf_raise_hold", "Single-leg calf hold", Domain.LEGS, Tier.BEGINNER, Equipment.NONE, listOf(M.CALVES), "High on one foot, change legs every set", MeasureUnit.SECONDS),
        // Coordination
        e("single_leg_reach", "Single-leg reach", Domain.LEGS, Tier.BEGINNER, Equipment.NONE, listOf(M.HAMSTRINGS, M.GLUTES), "Stand on one leg, reach forward, come back"),
        e("crab_toe_touch", "Crab toe touch", Domain.CORE, Tier.BEGINNER, Equipment.NONE, listOf(M.ABS, M.SHOULDERS), "Opposite hand to opposite foot"),
        e("sit_through", "Sit-through", Domain.CORE, Tier.INTERMEDIATE, Equipment.NONE, listOf(M.OBLIQUES, M.SHOULDERS), "From all fours, kick one leg through under you"),
        e("cartwheel", "Cartwheel", Domain.PUSH, Tier.INTERMEDIATE, Equipment.NONE, listOf(M.SHOULDERS, M.OBLIQUES), "Hand, hand, foot, foot on one line"),
        e("jump_180", "180 jump turn", Domain.LEGS, Tier.BEGINNER, Equipment.NONE, listOf(M.QUADS, M.CALVES), "Half a turn, land soft and still"),
        e("jump_360", "360 jump turn", Domain.LEGS, Tier.INTERMEDIATE, Equipment.NONE, listOf(M.QUADS, M.CALVES), "A full turn, arms close, land soft and still"),
        // Freestyle on the bar
        e("bar_swing", "Bar swing", Domain.PULL, Tier.BEGINNER, Equipment.BAR, listOf(M.BACK, M.FOREARMS), "Swing from the shoulders, body long"),
        e("swing_lift", "Swing and lift", Domain.PULL, Tier.INTERMEDIATE, Equipment.BAR, listOf(M.BACK, M.ABS), "At the top of the swing, lift your knees and float"),
        e("swing_90", "Swing 90", Domain.PULL, Tier.INTERMEDIATE, Equipment.BAR, listOf(M.BACK, M.OBLIQUES), "Let go at the back, turn a quarter and land on both feet"),
        e("swing_180", "Swing 180", Domain.PULL, Tier.INTERMEDIATE, Equipment.BAR, listOf(M.BACK, M.OBLIQUES), "Half a turn, catch the bar facing the other way", skill = true),
        e("swing_270", "Swing 270", Domain.PULL, Tier.ADVANCED, Equipment.BAR, listOf(M.BACK, M.OBLIQUES), "Three quarters of a turn, then land on both feet", skill = true),
        e("swing_360", "Swing 360", Domain.PULL, Tier.ADVANCED, Equipment.BAR, listOf(M.BACK, M.OBLIQUES), "Let go, turn fully, catch the bar", skill = true),
        e("pullup_360", "360 pull-up", Domain.PULL, Tier.LEGEND, Equipment.BAR, listOf(M.BACK, M.OBLIQUES), "Explode from a still hang, turn fully, catch", skill = true),
    ) + MoreExercises.list

    private val byId: Map<String, Exercise> = builtIn.associateBy { it.id }

    fun find(id: String, athlete: Athlete? = null): Exercise? =
        byId[id] ?: athlete?.customExercises?.firstOrNull { it.id == id }

    /** Built-in moves plus the athlete's own, built-in first. */
    fun all(athlete: Athlete?): List<Exercise> = builtIn + athlete?.customExercises.orEmpty()

    fun filter(list: List<Exercise>, f: ExerciseFilter): List<Exercise> {
        val q = f.query.trim().lowercase()
        return list.filter { x ->
            (q.isEmpty() || x.name.lowercase().contains(q) || x.muscles.any { it.displayName.lowercase().contains(q) }) &&
                (f.domain == null || x.domain == f.domain) &&
                (f.equipment == null || x.uses(f.equipment)) &&
                (f.level == null || x.level == f.level) &&
                (f.muscle == null || f.muscle in x.muscles) &&
                (!f.skillsOnly || x.skill) &&
                (!f.customOnly || x.custom)
        }
    }

    /** Counts per domain, for the library header. */
    fun countByDomain(list: List<Exercise>): Map<Domain, Int> = list.groupingBy { it.domain }.eachCount()
}
