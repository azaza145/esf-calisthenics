package com.esf.calisthenics.core.domain.training

import com.esf.calisthenics.core.model.Domain
import com.esf.calisthenics.core.model.Equipment
import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.Equipment as Q
import com.esf.calisthenics.core.model.Muscle as M

/**
 * Moves on parallel bars, parallettes, rings, bar, pole, rope and floor, and with added weight, that the first library
 * did not have. Each one has a drawing in [MoreMoveGuides]. Sources: docs/MOVES_RESEARCH.md.
 */
internal object MoreExercises {
    private val S = MeasureUnit.SECONDS
    private val B = Tier.BEGINNER
    private val I = Tier.INTERMEDIATE
    private val A = Tier.ADVANCED
    private val L = Tier.LEGEND

    private fun x(
        domain: Domain, id: String, name: String, level: Tier, equipment: Equipment, muscles: List<M>, cue: String,
        unit: MeasureUnit = MeasureUnit.REPS, skill: Boolean = false, also: List<Equipment> = emptyList(),
    ) = Exercise(id, name, domain, unit, cue, equipment, level, muscles, skill, alsoNeeds = also)

    private fun push(id: String, name: String, level: Tier, q: Equipment, m: List<M>, cue: String, unit: MeasureUnit = MeasureUnit.REPS, skill: Boolean = false, also: List<Equipment> = emptyList()) =
        x(Domain.PUSH, id, name, level, q, m, cue, unit, skill, also)
    private fun pull(id: String, name: String, level: Tier, q: Equipment, m: List<M>, cue: String, unit: MeasureUnit = MeasureUnit.REPS, skill: Boolean = false, also: List<Equipment> = emptyList()) =
        x(Domain.PULL, id, name, level, q, m, cue, unit, skill, also)
    private fun legs(id: String, name: String, level: Tier, q: Equipment, m: List<M>, cue: String, unit: MeasureUnit = MeasureUnit.REPS, also: List<Equipment> = emptyList()) =
        x(Domain.LEGS, id, name, level, q, m, cue, unit, false, also)
    private fun core(id: String, name: String, level: Tier, q: Equipment, m: List<M>, cue: String, unit: MeasureUnit = MeasureUnit.REPS, skill: Boolean = false, also: List<Equipment> = emptyList()) =
        x(Domain.CORE, id, name, level, q, m, cue, unit, skill, also)

    private val triceps = listOf(M.TRICEPS, M.CHEST)
    private val shoulders = listOf(M.SHOULDERS, M.TRICEPS)
    private val planche = listOf(M.SHOULDERS, M.CHEST, M.ABS)
    private val back = listOf(M.BACK, M.BICEPS)
    private val lever = listOf(M.BACK, M.ABS)
    private val cross = listOf(M.CHEST, M.BACK, M.SHOULDERS)
    private val thighs = listOf(M.QUADS, M.GLUTES)
    private val weight = listOf(Q.WEIGHT)

    val list: List<Exercise> = listOf(
        // --- parallel bars ---
        core("pbar_knee_raise", "Support knee raise", B, Q.DIP_BARS, listOf(M.ABS), "Arms locked, knees to hip height"),
        core("pbar_l_sit", "L-sit on parallel bars", I, Q.DIP_BARS, listOf(M.ABS, M.TRICEPS), "Legs level, shoulders pushed down", S),
        push("dip_hold", "Bottom dip hold", I, Q.DIP_BARS, triceps, "Stay with your elbows at 90°", S),
        push("pbar_swing", "Parallel-bar swing", I, Q.DIP_BARS, shoulders, "Swing from the shoulders, arms locked"),
        push("swing_dip", "Swinging dip", A, Q.DIP_BARS, triceps, "Dip as you swing forward, press as you swing back"),
        push("bar_walk", "Support walk", I, Q.DIP_BARS, shoulders, "Small hand steps along the bars, arms locked, count each step"),
        push("pbar_shoulder_stand", "Shoulder stand on the bars", I, Q.DIP_BARS, shoulders, "Upper arms on the bars, elbows wide, body straight", S, true),
        push("pbar_handstand", "Handstand on parallel bars", A, Q.DIP_BARS, shoulders, "Arms locked, body stacked, know your way down", S, true),
        push("pbar_hspu", "Deep handstand push-up on the bars", L, Q.DIP_BARS, shoulders, "Shoulders down to the bars, then lock out"),
        pull("pbar_row", "Row under the bars", B, Q.DIP_BARS, back, "Body straight, chest between the bars"),
        // --- parallettes ---
        core("straddle_l_sit", "Straddle L-sit", I, Q.PARALLETTES, listOf(M.ABS), "Legs wide and level, hands in front", S),
        push("l_sit_to_tuck_planche", "L-sit to tuck planche", A, Q.PARALLETTES, planche, "Arms locked, swing nothing, press the hips up"),
        push("one_leg_planche", "One-leg planche", A, Q.PARALLETTES, planche, "One leg straight, one knee in, hips level", S, true),
        push("half_lay_planche", "Half-lay planche", L, Q.PARALLETTES, planche, "Thighs in line with the body, knees bent", S, true),
        push("bent_arm_planche", "Bent-arm planche", A, Q.PARALLETTES, planche, "Elbows at 90° and off your body, body level", S, true),
        push("ninety_pushup", "90° push-up", L, Q.PARALLETTES, planche, "From a handstand to a bent-arm planche and back", skill = true),
        push("straddle_planche_pushup", "Straddle planche push-up", L, Q.PARALLETTES, planche, "Hips stay at shoulder height"),
        push("planche_pushup", "Full planche push-up", L, Q.PARALLETTES, planche, "Body level the whole way", skill = true),
        push("planche_press", "Planche press to handstand", L, Q.PARALLETTES, planche, "Arms locked from planche to handstand", skill = true),
        push("bent_arm_press", "Bent-arm press to handstand", A, Q.PARALLETTES, planche, "Lean with bent arms, hips over the shoulders, then press", skill = true),
        push("one_arm_planche", "One-arm planche", L, Q.PARALLETTES, planche, "Straddled, one locked arm, hips square", S, true),
        // --- rings ---
        core("ring_l_sit", "Ring L-sit", I, Q.RINGS, listOf(M.ABS, M.TRICEPS), "Rings still, legs level", S),
        pull("inverted_hang", "Inverted hang", B, Q.RINGS, listOf(M.BACK, M.SHOULDERS), "Upside down, body straight, toes up", S),
        pull("ring_face_pull", "Ring face pull", B, Q.RINGS, listOf(M.BACK, M.SHOULDERS), "Rings to your forehead, elbows high"),
        pull("ring_curl", "Ring biceps curl", B, Q.RINGS, listOf(M.BICEPS), "Elbows stay up, body rigid"),
        push("ring_triceps_extension", "Ring triceps extension", I, Q.RINGS, listOf(M.TRICEPS), "Elbows point down, body rigid"),
        core("ring_rollout", "Ring rollout", I, Q.RINGS, listOf(M.ABS, M.SHOULDERS), "Arms reach forward, hips don't sag"),
        push("ring_fly", "Ring fly", A, Q.RINGS, listOf(M.CHEST, M.SHOULDERS), "Open your arms wide, elbows slightly bent"),
        push("ring_archer_pushup", "Ring archer push-up", A, Q.RINGS, triceps, "One arm bends, the other slides out straight"),
        push("bulgarian_pushup", "Bulgarian ring push-up", I, Q.RINGS, triceps, "Rings turned in and wide at the bottom, out at the top"),
        push("bulgarian_dip", "Bulgarian ring dip", A, Q.RINGS, triceps, "Rings turned in, elbows wide at the bottom"),
        pull("ring_archer_pullup", "Ring archer pull-up", A, Q.RINGS, back, "One arm pulls, the other opens out straight"),
        pull("back_lever_pullout", "Pull out of the back lever", A, Q.RINGS, listOf(M.SHOULDERS, M.BACK), "From German hang to inverted hang, body straight"),
        pull("ring_strict_muscle_up", "Slow ring muscle-up", L, Q.RINGS, listOf(M.BACK, M.TRICEPS, M.CHEST), "False grip, no swing, rings close to the chest"),
        push("ring_shoulder_stand", "Ring shoulder stand", A, Q.RINGS, shoulders, "Elbows close, hips over the rings", S, true),
        push("ring_handstand", "Ring handstand", L, Q.RINGS, shoulders, "Rings turned out, arms off the straps", S, true),
        push("ring_planche", "Ring planche", L, Q.RINGS, planche, "Rings turned out, body level", S, true),
        pull("assisted_cross", "Assisted iron cross", A, Q.RINGS, cross, "Feet or a band take part of the weight, arms straight", S),
        pull("l_cross", "L-sit cross", L, Q.RINGS, cross, "An iron cross with the legs level in front", S, true),
        pull("cross_pull", "Iron cross pull", L, Q.RINGS, cross, "From the cross up to support, arms straight", skill = true),
        pull("butterfly", "Butterfly", L, Q.RINGS, cross, "From a dead hang to the cross, arms straight", skill = true),
        pull("azarian", "Azarian", L, Q.RINGS, cross, "Roll from the back lever up to the cross", skill = true),
        pull("nakayama", "Nakayama", L, Q.RINGS, cross, "From the front lever up to the cross, arms opening", skill = true),
        push("inverted_cross", "Inverted cross", L, Q.RINGS, cross, "A cross upside down, body vertical", S, true),
        pull("victorian", "Victorian cross", L, Q.RINGS, cross, "Face up, body level at ring height, arms straight", S, true),
        pull("pelican_curl", "Pelican curl", L, Q.RINGS, listOf(M.BICEPS, M.CHEST), "Lean back between the rings, curl yourself up", skill = true),
        legs("ring_pistol", "Ring-assisted pistol", B, Q.RINGS, thighs, "Hold the rings lightly, per leg"),
        // --- bar, holds ---
        pull("active_hang", "Active hang", B, Q.BAR, listOf(M.BACK, M.FOREARMS), "Shoulders down, neck long, arms straight", S),
        pull("one_arm_hang", "One-arm hang", I, Q.BAR, listOf(M.FOREARMS, M.BACK), "Shoulder pulled down, no spinning", S),
        core("hanging_l_sit", "Hanging L-sit", I, Q.BAR, listOf(M.ABS), "Legs level, no swing", S),
        pull("one_leg_front_lever", "One-leg front lever", A, Q.BAR, lever, "One leg straight, one knee in, hips up", S, true),
        pull("one_arm_front_lever", "One-arm front lever", L, Q.BAR, lever, "Body turned a little toward the working arm", S, true),
        pull("front_lever_touch", "Front lever touch", L, Q.BAR, lever, "Elbows bent, bar against your waist, body level", S, true),
        pull("front_lever_raise", "Front lever raise", A, Q.BAR, lever, "From a hang to the lever, body and arms straight"),
        pull("front_lever_pullup", "Front lever pull-up", L, Q.BAR, lever, "Bar to the waist, body stays level", skill = true),
        pull("straddle_back_lever", "Straddle back lever", A, Q.BAR, listOf(M.SHOULDERS, M.BACK), "Legs wide, face down, arms straight", S, true),
        pull("one_arm_back_lever", "One-arm back lever", L, Q.BAR, listOf(M.SHOULDERS, M.BACK), "Face down on one straight arm", S, true),
        pull("back_lever_pullup", "Back lever pull-up", L, Q.BAR, listOf(M.BICEPS, M.SHOULDERS), "Pull the bar to your lower back, body level", skill = true),
        pull("reverse_planche", "Reverse planche", L, Q.BAR, listOf(M.SHOULDERS, M.BACK), "Face up above the bar, arms straight behind you", S, true),
        // --- bar, strength and swings ---
        pull("pull_over", "Pull-over", I, Q.BAR, listOf(M.BACK, M.ABS), "Hips to the bar, legs over, finish on top", skill = true),
        pull("negative_muscle_up", "Negative muscle-up", A, Q.BAR, listOf(M.BACK, M.TRICEPS), "Start on top, roll back slowly through the turn"),
        pull("kipping_muscle_up", "Kipping muscle-up", I, Q.BAR, listOf(M.BACK, M.TRICEPS), "Swing, pull at the back of the swing, lean over fast"),
        pull("lsit_muscle_up", "L-sit muscle-up", L, Q.BAR, listOf(M.BACK, M.ABS, M.TRICEPS), "Legs level from the hang to the top"),
        pull("one_arm_muscle_up", "One-arm muscle-up", L, Q.BAR, listOf(M.BACK, M.TRICEPS, M.FOREARMS), "One hand from hang to support", skill = true),
        pull("muscle_up_360", "Muscle-up 360", L, Q.BAR, listOf(M.BACK, M.OBLIQUES), "Push off on top, full turn, catch the bar", skill = true),
        pull("hefesto", "Hefesto", L, Q.BAR, listOf(M.BICEPS, M.SHOULDERS), "Bar behind you, underhand, curl yourself up onto it", skill = true),
        pull("towel_pullup", "Towel pull-up", A, Q.BAR, listOf(M.FOREARMS, M.BACK), "One towel in each hand, squeeze hard"),
        pull("around_the_world", "Around-the-world pull-up", A, Q.BAR, back, "Up on one side, across, down on the other"),
        pull("assisted_one_arm_pullup", "Assisted one-arm pull-up", A, Q.BAR, back, "The free hand holds a towel or band, as low as you can"),
        pull("back_hip_circle", "Back hip circle", I, Q.BAR, listOf(M.ABS, M.BACK), "Bar stays at your hips all the way around", skill = true),
        pull("bar_kip", "Kip to support", A, Q.BAR, listOf(M.BACK, M.ABS), "Swing, toes to the bar, kick up and press", skill = true),
        pull("giant_swing", "Giant swing", L, Q.BAR, listOf(M.SHOULDERS, M.BACK), "A full circle around the bar with straight arms", skill = true),
        pull("alley_oop", "Alley-oop", A, Q.BAR, listOf(M.BACK, M.ABS), "Swing back, let go, pass over the bar and catch it", skill = true),
        pull("gienger", "Gienger", L, Q.BAR, listOf(M.BACK, M.OBLIQUES), "Let go at the front, flip with a half turn, catch", skill = true),
        pull("shrimp_flip", "Shrimp flip", L, Q.BAR, listOf(M.BACK, M.ABS), "From a tucked swing, flip backward and catch the bar", skill = true),
        pull("swing_540", "Swing 540", L, Q.BAR, listOf(M.BACK, M.OBLIQUES), "One and a half turns, catch facing the other way", skill = true),
        pull("swing_720", "Swing 720", L, Q.BAR, listOf(M.BACK, M.OBLIQUES), "Two full turns before you catch the bar", skill = true),
        // --- pole ---
        core("vertical_flag", "Vertical flag", I, Q.POLE, listOf(M.OBLIQUES, M.SHOULDERS), "Upside down beside the pole, bottom arm locked", S, true),
        core("straddle_flag", "Straddle human flag", A, Q.POLE, listOf(M.OBLIQUES, M.SHOULDERS), "Legs wide, hips level", S, true),
        core("shoulder_flag", "Shoulder flag", I, Q.POLE, listOf(M.ABS, M.OBLIQUES), "Pole on your shoulder, body straight and level", S, true),
        // --- rope, wall bars, bands ---
        pull("rope_climb", "Rope climb", A, Q.ROPE, listOf(M.BACK, M.BICEPS, M.FOREARMS), "Count each pull, come down hand under hand"),
        pull("lsit_rope_climb", "L-sit rope climb", L, Q.ROPE, listOf(M.BACK, M.FOREARMS, M.ABS), "Legs level, arms only, count each pull"),
        core("wall_bar_leg_raise", "Wall-bar leg raise", I, Q.WALL_BARS, listOf(M.ABS), "Back flat on the bars, no swing"),
        pull("band_front_lever", "Band front lever", I, Q.BAR, lever, "Band under your hips or feet, body level", S, also = listOf(Q.BAND)),
        push("band_planche", "Band planche", A, Q.DIP_BARS, planche, "Band under your hips, arms locked, body level", S, also = listOf(Q.BAND)),
        pull("band_muscle_up", "Band muscle-up", I, Q.BAR, listOf(M.BACK, M.TRICEPS), "Band under your feet, learn the turn over the bar", also = listOf(Q.BAND)),
        // --- floor: hands ---
        push("scapula_pushup", "Scapula push-up", B, Q.NONE, listOf(M.SHOULDERS, M.CHEST), "Arms locked, only the shoulder blades move"),
        push("headstand", "Headstand", B, Q.NONE, listOf(M.SHOULDERS, M.ABS), "Head and hands make a triangle, weight on the hands", S, true),
        push("forearm_stand", "Forearm stand", I, Q.NONE, listOf(M.SHOULDERS), "Elbows shoulder width, push the floor away", S, true),
        push("wall_walk", "Wall walk", B, Q.WALL, listOf(M.SHOULDERS, M.ABS), "Walk your feet up and your hands in, then back"),
        push("handstand_walk", "Handstand walk", I, Q.NONE, listOf(M.SHOULDERS, M.ABS), "Short hand steps, lean first, count each step", skill = true),
        push("handstand_shoulder_tap", "Handstand shoulder tap", A, Q.WALL, listOf(M.SHOULDERS, M.ABS), "Shift, tap, change hands, hips still"),
        push("press_handstand", "Press to handstand", A, Q.NONE, listOf(M.SHOULDERS, M.ABS), "Arms locked, shoulders in front, float the feet up", skill = true),
        push("tiger_bend", "Tiger bend push-up", L, Q.NONE, listOf(M.TRICEPS, M.SHOULDERS), "Handstand to forearm stand and back up", skill = true),
        push("hollow_back", "Hollow back", A, Q.NONE, listOf(M.SHOULDERS, M.LOWER_BACK), "Forearm stand, chest through, hips and legs behind", S, true),
        push("japanese_handstand", "Japanese handstand", A, Q.NONE, listOf(M.SHOULDERS), "Hands very wide, arms locked", S, true),
        push("one_arm_elbow_lever", "One-arm elbow lever", A, Q.NONE, listOf(M.ABS, M.SHOULDERS), "One elbow under the hip, legs wide, body level", S, true),
        push("forearm_planche", "Forearm planche", L, Q.NONE, planche, "Forearms on the floor, body level above them", S, true),
        push("dragon_press", "Dragon press", A, Q.NONE, listOf(M.ABS, M.TRICEPS), "Only the upper back and straight arms touch the floor", S, true),
        push("floor_victorian", "Floor Victorian", L, Q.NONE, cross, "Face up, only the forearms or hands touch the floor", S, true),
        push("sphinx_pushup", "Sphinx push-up", I, Q.NONE, listOf(M.TRICEPS), "From the forearms to locked arms, elbows in"),
        push("hindu_pushup", "Hindu push-up", I, Q.NONE, listOf(M.CHEST, M.SHOULDERS), "Hips high, dive under, chest up"),
        // --- floor: bridge, core, back ---
        core("bridge", "Bridge", B, Q.NONE, listOf(M.LOWER_BACK, M.GLUTES), "Push through your shoulders, hips high", S),
        core("bridge_pushup", "Bridge push-up", I, Q.NONE, listOf(M.LOWER_BACK, M.SHOULDERS), "Head to the floor and back up"),
        core("reverse_plank", "Reverse plank", B, Q.NONE, listOf(M.GLUTES, M.LOWER_BACK), "Face up, hips high, arms locked", S),
        core("compression_lift", "Seated leg lift", I, Q.NONE, listOf(M.ABS), "Hands by your knees, lift straight legs"),
        pull("prone_pull", "Prone lat pull", B, Q.NONE, listOf(M.BACK), "Face down, chest up, pull your elbows to your ribs"),
        pull("table_row", "Table row", B, Q.NONE, back, "Under a heavy, stable table, chest to its edge"),
        // --- legs ---
        legs("horse_stance", "Horse stance", B, Q.NONE, listOf(M.QUADS, M.GLUTES), "Feet very wide, thighs level, back tall", S),
        legs("box_pistol", "Pistol to a bench", B, Q.BENCH, thighs, "Sit down slowly on one leg and stand up, per leg"),
        legs("reverse_nordic", "Reverse nordic", I, Q.NONE, listOf(M.QUADS), "Kneel, lean back in one line from knee to head"),
        legs("hamstring_walkout", "Hamstring walkout", B, Q.NONE, listOf(M.HAMSTRINGS, M.GLUTES), "From a bridge, walk your heels out and back"),
        legs("tibialis_raise", "Tibialis raise", B, Q.WALL, listOf(M.CALVES), "Back on the wall, lift your toes high"),
        legs("broad_jump", "Broad jump", I, Q.NONE, thighs, "Jump far, land soft and still"),
        // --- added weight ---
        pull("weighted_pullup", "Weighted pull-up", A, Q.BAR, back, "Dead hang, chin clearly over the bar, no kick", also = weight),
        pull("weighted_chinup", "Weighted chin-up", A, Q.BAR, listOf(M.BICEPS, M.BACK), "Underhand, full hang every rep", also = weight),
        push("weighted_dip", "Weighted dip", A, Q.DIP_BARS, triceps, "Upper arms level with the bars, then lock out", also = weight),
        pull("weighted_muscle_up", "Weighted muscle-up", L, Q.BAR, listOf(M.BACK, M.TRICEPS, M.CHEST), "Both elbows over together, lock out on top", skill = true, also = weight),
        legs("barbell_squat", "Barbell back squat", I, Q.BARBELL, thighs, "Hips below knees, whole foot down"),
        push("weighted_pushup", "Weighted push-up", I, Q.NONE, triceps, "Weight high on your back or in a vest, hips don't sag", also = weight),
        push("weighted_ring_dip", "Weighted ring dip", L, Q.RINGS, triceps, "Rings still before every rep", also = weight),
        pull("weighted_row", "Weighted row", I, Q.BAR, back, "Vest on, chest to the bar", also = weight),
        legs("weighted_pistol", "Weighted pistol squat", A, Q.NONE, thighs, "Hold the weight in front, per leg", also = weight),
        legs("weighted_split_squat", "Weighted split squat", I, Q.BENCH, thighs, "Rear foot on the bench, per leg", also = weight),
        legs("weighted_lunge", "Weighted lunge", I, Q.NONE, thighs, "Vest or two weights, long step", also = weight),
        legs("weighted_calf_raise", "Weighted calf raise", B, Q.NONE, listOf(M.CALVES), "Pause at the top and at the bottom", also = weight),
        core("weighted_leg_raise", "Weighted leg raise", A, Q.BAR, listOf(M.ABS), "Light ankle weights, legs straight, no swing", also = weight),
        core("weighted_plank", "Weighted plank", I, Q.NONE, listOf(M.ABS), "Plate on your lower back, hips level", S, also = weight),
        pull("weighted_hang", "Weighted hang", I, Q.BAR, listOf(M.FOREARMS, M.BACK), "Shoulders pulled down, both hands", S, also = weight),
        // --- stretches and moves for the joints (Mobility): no equipment, for everybody ---
        legs("hip_flexor_stretch", "Hip flexor stretch", B, Q.NONE, listOf(M.QUADS), "Kneel on one knee, tuck your hips under, then move forward, per leg", S),
        legs("couch_stretch", "Couch stretch", B, Q.WALL, listOf(M.QUADS), "Back shin up the wall, glute tight, chest tall, per leg", S),
        legs("forward_fold", "Seated forward fold", B, Q.NONE, listOf(M.HAMSTRINGS), "Fold from the hips with a long back", S),
        legs("deep_squat_hold", "Deep squat hold", B, Q.NONE, listOf(M.GLUTES, M.CALVES), "Heels down, elbows push the knees out", S),
        legs("calf_stretch", "Calf stretch at the wall", B, Q.WALL, listOf(M.CALVES), "Back leg straight, heel on the floor, per leg", S),
        legs("knee_hug", "Knee hug", B, Q.NONE, listOf(M.GLUTES), "On your back, pull both knees to your chest", S),
        pull("downward_dog", "Downward dog", B, Q.NONE, listOf(M.BACK, M.HAMSTRINGS, M.CALVES), "Push the floor away, hips high, heels toward the floor", S),
        core("cobra_stretch", "Cobra stretch", B, Q.NONE, listOf(M.ABS), "Hips stay low, shoulders away from your ears", S),
        pull("child_pose", "Child's pose", B, Q.NONE, listOf(M.BACK), "Hips to your heels, reach far forward", S),
        push("seated_shoulder_stretch", "Seated shoulder stretch", B, Q.NONE, listOf(M.SHOULDERS, M.CHEST), "Hands behind you, slide your hips forward", S),
        pull("wall_shoulder_stretch", "Wall shoulder stretch", B, Q.WALL, listOf(M.BACK, M.SHOULDERS), "Hands on the wall, let your chest sink", S),
        push("wrist_rock", "Wrist rocks", B, Q.NONE, listOf(M.FOREARMS), "On hands and knees, move your shoulders past your fingers"),
        legs("rock_back", "Rock back", B, Q.NONE, listOf(M.GLUTES), "On hands and knees, sit back to your heels with a long back"),
        core("dog_to_plank", "Dog to plank", B, Q.NONE, listOf(M.HAMSTRINGS, M.CALVES), "Hips high, then forward to a plank and back"),
        legs("squat_to_stand", "Squat to stand", B, Q.NONE, listOf(M.HAMSTRINGS), "Hold your toes, sit deep, then straighten your legs"),
        legs("leg_swing", "Leg swings", B, Q.NONE, listOf(M.HAMSTRINGS), "Loose leg, tall body, a little higher each time, per leg"),
        legs("hip_hinge", "Hip hinge", B, Q.NONE, listOf(M.HAMSTRINGS, M.GLUTES), "Push your hips back with a flat back"),
        pull("arm_sweep", "Arm sweeps", B, Q.NONE, listOf(M.SHOULDERS), "Straight arms from behind you to overhead, ribs down"),
    )
}
