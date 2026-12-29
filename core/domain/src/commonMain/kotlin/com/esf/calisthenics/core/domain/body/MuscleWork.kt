package com.esf.calisthenics.core.domain.body

import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.Muscle

/**
 * Which muscles an exercise works, and how much of a set each of them gets: 1 for the ones that do the work, 0.5 for the
 * helpers, 0.25 for those that only hold the body still.
 *
 * Counting a helper as half a set is how research on training volume fits growth and strength best (Pelland and others,
 * 2024). Who does the work comes from muscle activity studies where there are some (docs/MUSCLES.md) and from the joints
 * that move everywhere else. It is a careful estimate, not a measurement of the athlete.
 */
object MuscleWork {
    const val MAIN = 1.0
    const val HELPER = 0.5
    const val STEADY = 0.25

    /** "main | helpers | steady" */
    private fun load(text: String): Map<String, Double> {
        val (main, help, steady) = text.split('|').map { it.trim() }
        return buildMap {
            fun put(ids: String, x: Double) = ids.split(' ').filter { it.isNotEmpty() }.forEach { id ->
                for (m in bundles[id] ?: listOf(id)) if ((this[m] ?: 0.0) < x) this[m] = x
            }
            put(steady, STEADY); put(help, HELPER); put(main, MAIN)
        }
    }

    /** Short names for muscles that work together. */
    private val bundles = mapOf(
        "CHEST" to listOf("pec_middle", "pec_lower"),
        "TRICEPS" to listOf("triceps_long", "triceps_lateral", "triceps_medial"),
        "BICEPS" to listOf("biceps_long", "biceps_short"),
        "QUADS" to listOf("vastus_lateralis", "vastus_medialis", "vastus_intermedius"),
        "HAMS" to listOf("biceps_femoris_long", "semitendinosus", "semimembranosus"),
        "ADD" to listOf("adductor_longus", "adductor_brevis", "adductor_magnus"),
        "CALVES" to listOf("calf_inner", "calf_outer", "soleus"),
        "CUFF" to listOf("infraspinatus", "teres_minor", "supraspinatus", "subscapularis"),
        "GRIP" to listOf("finger_flexors", "deep_finger_flexors"),
        "WRIST" to listOf("flexor_carpi_radialis", "flexor_carpi_ulnaris", "hand"),
        "OBLIQUES" to listOf("external_oblique", "internal_oblique"),
        "TRUNK" to listOf("abs", "external_oblique", "internal_oblique", "transversus"),
        "ERECTORS" to listOf("longissimus", "iliocostalis", "spinalis", "multifidus"),
        "HIPFLEX" to listOf("psoas", "iliacus", "rectus_femoris"),
        "SIDEHIP" to listOf("glute_med", "glute_min"),
        "ANKLE" to listOf("tibialis_posterior", "fibularis", "foot", "toe_flexors"),
        "BLADES" to listOf("trap_middle", "trap_lower", "rhomboids"),
    )

    private class Pattern(val muscles: String, vararg val ids: String)

    private val patterns: List<Pattern> = listOf(
        // --- pushing ---
        Pattern("CHEST triceps_lateral triceps_medial | delt_front pec_upper serratus triceps_long | TRUNK CUFF coracobrachialis rectus_femoris",
            "incline_pushup", "knee_pushup", "wall_pushup", "pushup", "clap_pushup", "parallette_pushup", "weighted_pushup"),
        Pattern("pec_middle pec_lower pec_upper | delt_front triceps_lateral triceps_medial coracobrachialis | serratus TRUNK CUFF biceps_short",
            "wide_pushup"),
        Pattern("TRICEPS pec_middle | delt_front pec_upper pec_lower | serratus TRUNK CUFF anconeus", "diamond_pushup"),
        Pattern("pec_upper pec_middle delt_front triceps_lateral triceps_medial | serratus pec_lower triceps_long | TRUNK CUFF", "decline_pushup"),
        Pattern("CHEST TRICEPS | delt_front pec_upper serratus coracobrachialis OBLIQUES | abs transversus CUFF biceps_short", "archer_pushup", "typewriter_pushup", "ring_archer_pushup"),
        Pattern("CHEST TRICEPS OBLIQUES | delt_front pec_upper serratus abs | transversus CUFF lats SIDEHIP", "one_arm_pushup"),
        Pattern("CHEST triceps_lateral triceps_medial | delt_front pec_upper triceps_long biceps_long biceps_short | serratus TRUNK CUFF coracobrachialis",
            "ring_pushup", "bulgarian_pushup"),
        Pattern("CHEST pec_upper triceps_lateral delt_front | TRICEPS serratus abs | glute_max ERECTORS CALVES", "superman_pushup"),
        Pattern("CHEST triceps_lateral triceps_medial delt_front | serratus pec_upper ERECTORS triceps_long | TRUNK glute_max", "hindu_pushup"),
        Pattern("TRICEPS | delt_front pec_middle | serratus TRUNK anconeus WRIST", "sphinx_pushup", "ring_triceps_extension"),
        Pattern("CHEST triceps_lateral triceps_medial | delt_front serratus triceps_long | TRUNK CUFF", "pushup_hold"),
        Pattern("delt_front delt_side TRICEPS | pec_upper trap_upper serratus | trap_lower CUFF TRUNK WRIST", "pike_pushup", "elevated_pike_pushup"),
        Pattern("delt_front delt_side TRICEPS | trap_upper serratus pec_upper trap_lower | CUFF TRUNK WRIST glute_max",
            "wall_hspu", "freestanding_hspu", "deficit_hspu", "pbar_hspu"),
        Pattern("TRICEPS delt_front | delt_side trap_upper serratus | CUFF TRUNK WRIST", "tiger_bend"),
        Pattern("delt_front serratus delt_side trap_upper | TRICEPS trap_lower WRIST | CUFF TRUNK glute_max pec_upper",
            "wall_handstand", "handstand", "pbar_handstand", "ring_handstand", "japanese_handstand", "forearm_stand"),
        Pattern("delt_front serratus delt_side trap_upper | TRICEPS trap_lower WRIST abs OBLIQUES | CUFF transversus glute_max pec_upper",
            "handstand_shoulder_tap", "handstand_walk", "wall_walk"),
        Pattern("delt_front serratus delt_side trap_upper OBLIQUES | TRICEPS trap_lower WRIST CUFF | TRUNK glute_max SIDEHIP", "one_arm_handstand"),
        Pattern("delt_front delt_side serratus | ERECTORS trap_upper glute_max TRICEPS | CUFF WRIST spinalis", "hollow_back"),
        Pattern("delt_front TRICEPS | serratus trap_upper TRUNK | WRIST CUFF", "headstand", "pbar_shoulder_stand", "ring_shoulder_stand"),
        Pattern("delt_front serratus biceps_long | biceps_short pec_upper CHEST CUFF WRIST TRICEPS abs | TRUNK coracobrachialis ERECTORS glute_max",
            "planche_lean", "tuck_planche", "adv_tuck_planche", "one_leg_planche", "half_lay_planche", "straddle_planche", "full_planche", "ring_planche", "one_arm_planche", "band_planche"),
        Pattern("delt_front serratus pec_lower pec_middle triceps_lateral triceps_medial | biceps_long triceps_long pec_upper WRIST abs | CUFF TRUNK ERECTORS glute_max",
            "pseudo_planche_pushup", "tuck_planche_pushup", "straddle_planche_pushup", "planche_pushup", "bent_arm_planche", "ninety_pushup", "bent_arm_press"),
        Pattern("delt_front serratus trap_upper | delt_side biceps_long TRUNK HIPFLEX WRIST CHEST | TRICEPS CUFF trap_lower", "press_handstand", "planche_press", "l_sit_to_tuck_planche"),
        Pattern("delt_front CHEST biceps_long serratus | biceps_short coracobrachialis lats CUFF | TRUNK ERECTORS glute_max", "maltese"),
        Pattern("abs delt_front | TRICEPS serratus ERECTORS WRIST glute_max | CUFF BICEPS OBLIQUES HAMS", "elbow_lever", "one_arm_elbow_lever"),
        Pattern("delt_front serratus abs | CHEST pec_upper ERECTORS glute_max | CUFF OBLIQUES HAMS", "forearm_planche"),
        Pattern("serratus | pec_minor trap_lower CHEST | TRUNK TRICEPS", "scapula_pushup"),
        Pattern("delt_front WRIST | TRICEPS serratus abs pec_upper | CUFF HIPFLEX", "crow_pose", "frog_stand"),
        Pattern("CHEST pec_upper | delt_front coracobrachialis biceps_short | serratus TRUNK CUFF triceps_lateral", "ring_fly"),
        // --- dips and supports ---
        Pattern("TRICEPS | pec_lower delt_front | anconeus rhomboids", "bench_dip"),
        Pattern("TRICEPS pec_lower pec_middle | delt_front pec_minor trap_lower | CUFF rhomboids lats serratus",
            "bar_dip", "straight_bar_dip", "swing_dip", "weighted_dip", "russian_dip", "impossible_dip"),
        Pattern("TRICEPS CHEST | delt_front pec_minor BICEPS lats | CUFF coracobrachialis trap_lower serratus", "ring_dip", "bulgarian_dip", "weighted_ring_dip"),
        Pattern("TRICEPS delt_rear | lats delt_front trap_middle | CUFF rhomboids teres_major", "korean_dip"),
        Pattern("TRICEPS pec_lower | trap_lower pec_minor lats delt_front | TRUNK CUFF WRIST", "support_hold", "dip_hold", "pbar_swing", "bar_walk"),
        Pattern("TRICEPS pec_lower biceps_long | trap_lower pec_minor lats CUFF supinator | TRUNK WRIST", "ring_support_hold"),
        // --- pulling ---
        Pattern("lats brachialis | BICEPS teres_major delt_rear trap_lower trap_middle brachioradialis GRIP | infraspinatus rhomboids pec_lower abs triceps_long",
            "pullup", "band_pullup", "negative_pullup", "commando_pullup", "ring_pullup", "weighted_pullup", "towel_pullup", "typewriter_pullup", "around_the_world"),
        Pattern("lats teres_major | trap_lower trap_middle brachialis delt_rear GRIP | BICEPS infraspinatus rhomboids abs", "wide_pullup"),
        Pattern("lats BICEPS brachialis | teres_major pec_lower trap_lower GRIP | delt_rear infraspinatus rhomboids abs brachioradialis", "chinup", "weighted_chinup", "flexed_arm_hang"),
        Pattern("lats brachialis trap_middle rhomboids | BICEPS trap_lower delt_rear teres_major GRIP | infraspinatus abs brachioradialis",
            "chest_to_bar", "explosive_pullup", "clap_pullup"),
        Pattern("lats brachialis trap_middle rhomboids | BICEPS trap_lower delt_rear teres_major GRIP OBLIQUES | infraspinatus abs brachioradialis", "pullup_360"),
        Pattern("lats abs | brachialis BICEPS HIPFLEX trap_lower GRIP | teres_major delt_rear rectus_femoris OBLIQUES", "lsit_pullup"),
        Pattern("lats brachialis BICEPS | teres_major GRIP trap_lower delt_rear OBLIQUES brachioradialis | infraspinatus rhomboids abs",
            "archer_pullup", "ring_archer_pullup", "one_arm_pullup", "one_arm_chin_negative", "assisted_one_arm_pullup"),
        Pattern("trap_middle rhomboids lats | BICEPS brachialis delt_rear trap_lower | infraspinatus teres_major teres_minor ERECTORS glute_max GRIP",
            "australian_row", "ring_row", "pbar_row", "table_row", "weighted_row"),
        Pattern("delt_rear trap_middle infraspinatus | rhomboids trap_lower teres_minor | BICEPS GRIP TRUNK", "ring_face_pull"),
        Pattern("trap_lower lats | rhomboids teres_major delt_rear | ERECTORS infraspinatus", "prone_pull"),
        Pattern("BICEPS | brachialis brachioradialis GRIP | delt_front TRUNK", "ring_curl"),
        Pattern("BICEPS pec_upper | delt_front CHEST brachialis coracobrachialis | GRIP CUFF TRUNK", "pelican_curl"),
        Pattern("trap_lower lats | GRIP serratus rhomboids | teres_major", "scapula_pullup", "active_hang"),
        Pattern("GRIP | flexor_carpi_ulnaris hand trap_lower thumb_long | lats brachioradialis teres_major", "dead_hang", "towel_hang", "one_arm_hang", "weighted_hang"),
        Pattern("lats TRICEPS brachialis pec_lower | BICEPS trap_lower delt_front pronator_teres GRIP teres_major | TRUNK CUFF rhomboids flexor_carpi_ulnaris",
            "bar_muscle_up", "ring_muscle_up", "strict_muscle_up", "ring_strict_muscle_up", "negative_muscle_up", "kipping_muscle_up", "one_arm_muscle_up",
            "band_muscle_up", "weighted_muscle_up"),
        Pattern("lats TRICEPS brachialis pec_lower | BICEPS trap_lower delt_front pronator_teres GRIP teres_major abs OBLIQUES HIPFLEX | CUFF rhomboids flexor_carpi_ulnaris",
            "lsit_muscle_up", "muscle_up_360"),
        Pattern("lats abs | teres_major triceps_long rhomboids trap_lower delt_rear OBLIQUES GRIP | glute_max rectus_femoris CUFF ERECTORS pec_lower",
            "tuck_front_lever", "adv_tuck_front_lever", "straddle_front_lever", "front_lever", "one_leg_front_lever", "one_arm_front_lever", "front_lever_raise", "band_front_lever"),
        Pattern("lats abs brachialis rhomboids | BICEPS delt_rear trap_middle teres_major GRIP | OBLIQUES glute_max infraspinatus", "front_lever_row", "front_lever_touch", "front_lever_pullup"),
        Pattern("biceps_long delt_front CHEST | biceps_short ERECTORS glute_max lats coracobrachialis GRIP | HAMS abs CUFF",
            "back_lever_tuck", "straddle_back_lever", "back_lever", "one_arm_back_lever", "back_lever_pullout", "back_lever_pullup"),
        Pattern("delt_front biceps_long | CHEST lats abs GRIP | CUFF rhomboids", "skin_the_cat", "german_hang"),
        Pattern("lats | GRIP trap_middle abs | ERECTORS glute_max delt_rear", "inverted_hang"),
        Pattern("lats pec_lower pec_middle teres_major | BICEPS coracobrachialis triceps_long CUFF delt_rear | TRUNK trap_lower GRIP",
            "iron_cross", "assisted_cross", "l_cross", "cross_pull", "butterfly", "azarian", "nakayama"),
        Pattern("delt_side delt_front trap_upper | biceps_long serratus TRICEPS CHEST | CUFF TRUNK", "inverted_cross"),
        Pattern("lats delt_rear triceps_long | rhomboids trap_middle teres_major abs pec_lower | ERECTORS glute_max CUFF", "victorian", "floor_victorian", "reverse_planche"),
        Pattern("BICEPS brachialis | delt_front pec_lower TRICEPS GRIP | trap_middle CUFF", "hefesto"),
        Pattern("lats abs | GRIP HIPFLEX triceps_long OBLIQUES | delt_front ERECTORS glute_max pec_lower", "pull_over", "back_hip_circle", "bar_kip"),
        Pattern("lats GRIP | abs teres_major trap_lower OBLIQUES | ERECTORS glute_max HIPFLEX flexor_carpi_ulnaris",
            "bar_swing", "swing_lift", "swing_90", "swing_180", "swing_270", "swing_360", "swing_540", "swing_720", "alley_oop", "gienger", "shrimp_flip"),
        Pattern("lats delt_front GRIP | delt_side abs teres_major trap_upper | ERECTORS glute_max HIPFLEX WRIST", "giant_swing"),
        Pattern("lats brachialis BICEPS GRIP | brachioradialis trap_lower abs delt_rear | rhomboids hand ADD", "rope_climb", "lsit_rope_climb"),
        // --- legs ---
        Pattern("QUADS glute_max | adductor_magnus soleus rectus_femoris | HAMS SIDEHIP ERECTORS TRUNK ANKLE", "air_squat", "barbell_squat"),
        Pattern("QUADS | glute_max rectus_femoris | soleus ADD", "wall_sit"),
        Pattern("QUADS glute_max | SIDEHIP adductor_magnus rectus_femoris HAMS | CALVES TRUNK ANKLE",
            "lunge", "reverse_lunge", "bulgarian_split_squat", "split_squat_hold", "weighted_split_squat", "weighted_lunge"),
        Pattern("glute_max QUADS | SIDEHIP HAMS adductor_magnus | CALVES ANKLE TRUNK", "step_up"),
        Pattern("QUADS glute_max SIDEHIP | adductor_magnus ANKLE soleus HIPFLEX tibialis_anterior | HAMS TRUNK hip_rotators",
            "assisted_pistol", "pistol_squat", "dragon_pistol", "jumping_pistol", "shrimp_squat", "ring_pistol", "box_pistol", "weighted_pistol"),
        Pattern("QUADS ADD glute_max | gracilis SIDEHIP hip_rotators | HAMS TRUNK ANKLE", "cossack_squat", "horse_stance"),
        Pattern("glute_max | HAMS SIDEHIP | ERECTORS TRUNK adductor_magnus", "glute_bridge", "single_leg_glute_bridge"),
        Pattern("HAMS biceps_femoris_short | glute_max calf_inner calf_outer | ERECTORS TRUNK", "nordic_curl", "hamstring_walkout"),
        Pattern("QUADS rectus_femoris | abs | glute_max TRUNK tibialis_anterior", "sissy_squat", "natural_leg_extension", "reverse_nordic"),
        Pattern("CALVES | ANKLE | QUADS", "calf_raise", "single_leg_calf_raise", "calf_raise_hold", "weighted_calf_raise"),
        Pattern("tibialis_anterior | toe_extensors | fibularis", "tibialis_raise"),
        Pattern("HAMS glute_max | SIDEHIP ERECTORS ANKLE | TRUNK hip_rotators soleus", "single_leg_reach"),
        Pattern("QUADS glute_max | CALVES HAMS rectus_femoris | SIDEHIP TRUNK ANKLE",
            "jump_lunge", "box_jump", "squat_jump", "broad_jump", "jump_180", "jump_360", "skater_jump"),
        // --- core ---
        Pattern("abs | OBLIQUES transversus | HIPFLEX scm", "crunch", "dead_bug"),
        Pattern("abs HIPFLEX | OBLIQUES transversus | ADD tfl", "lying_leg_raise", "compression_lift", "v_up", "hollow_rock"),
        Pattern("OBLIQUES abs | HIPFLEX transversus | scm", "bicycle_crunch", "russian_twist"),
        Pattern("ERECTORS glute_max | HAMS trap_lower | delt_rear semispinalis", "superman_hold", "arch_hold"),
        Pattern("abs transversus | OBLIQUES serratus QUADS | glute_max delt_front rectus_femoris", "plank", "weighted_plank"),
        Pattern("OBLIQUES quadratus_lumborum | SIDEHIP transversus delt_side | abs serratus", "side_plank"),
        Pattern("abs transversus | HIPFLEX OBLIQUES | serratus QUADS scm", "hollow_hold"),
        Pattern("abs HIPFLEX | OBLIQUES GRIP lats | tfl trap_lower", "hanging_knee_raise", "hanging_leg_raise", "toes_to_bar", "hanging_l_sit", "weighted_leg_raise", "wall_bar_leg_raise"),
        Pattern("OBLIQUES abs | lats HIPFLEX GRIP | quadratus_lumborum trap_lower", "windshield_wiper"),
        Pattern("abs | lats OBLIQUES transversus triceps_long serratus | glute_max pec_lower ERECTORS", "ab_wheel", "ring_rollout"),
        Pattern("abs | OBLIQUES lats transversus HIPFLEX | glute_max QUADS triceps_long", "dragon_flag", "dragon_flag_hold"),
        Pattern("abs | TRICEPS OBLIQUES lats transversus HIPFLEX | glute_max QUADS delt_rear", "dragon_press"),
        Pattern("HIPFLEX abs | TRICEPS trap_lower pec_minor QUADS pectineus | OBLIQUES tfl WRIST lats",
            "tuck_l_sit", "l_sit", "v_sit", "straddle_l_sit", "pbar_l_sit", "ring_l_sit", "pbar_knee_raise"),
        Pattern("delt_rear triceps_long HIPFLEX abs | trap_lower rhomboids lats QUADS | WRIST TRUNK", "manna"),
        Pattern("OBLIQUES lats delt_front | quadratus_lumborum delt_side serratus trap_upper BICEPS GRIP | abs SIDEHIP TRICEPS",
            "human_flag_tuck", "human_flag", "vertical_flag", "straddle_flag"),
        Pattern("abs OBLIQUES | lats BICEPS GRIP | glute_max HIPFLEX", "shoulder_flag"),
        Pattern("glute_max ERECTORS | delt_side trap_upper HAMS TRICEPS | QUADS WRIST", "bridge", "bridge_pushup"),
        Pattern("glute_max ERECTORS | HAMS delt_rear TRICEPS | rhomboids TRUNK", "reverse_plank"),
        Pattern("abs delt_front | OBLIQUES TRICEPS glute_max | HIPFLEX HAMS serratus", "crab_toe_touch"),
        Pattern("OBLIQUES delt_front | abs serratus TRICEPS | HIPFLEX SIDEHIP WRIST", "sit_through"),
        Pattern("delt_front OBLIQUES | delt_side serratus TRICEPS WRIST | SIDEHIP ADD CALVES", "cartwheel"),
        // --- conditioning ---
        Pattern("CALVES | delt_side SIDEHIP ADD | QUADS glute_max supraspinatus TRUNK", "jumping_jack", "step_jack", "star_jump"),
        Pattern("HIPFLEX CALVES | glute_max QUADS abs | HAMS TRUNK ANKLE", "high_knees", "march_in_place", "sprint_in_place"),
        Pattern("HAMS biceps_femoris_short CALVES | glute_max | TRUNK ANKLE", "butt_kicks"),
        Pattern("HIPFLEX abs | delt_front serratus TRICEPS OBLIQUES | QUADS CALVES CHEST", "mountain_climber", "plank_jack"),
        Pattern("delt_front QUADS | serratus TRICEPS TRUNK | rectus_femoris WRIST", "bear_crawl"),
        Pattern("QUADS CHEST triceps_lateral triceps_medial | glute_max delt_front abs CALVES HIPFLEX | serratus HAMS TRUNK",
            "burpee", "step_back_burpee", "sprawl", "burpee_box_jump", "devil_press_bw"),
        Pattern("QUADS CHEST lats brachialis | glute_max delt_front TRICEPS BICEPS abs CALVES GRIP | serratus HAMS trap_lower", "burpee_pullup", "muscle_up_burpee"),
        Pattern("QUADS HIPFLEX CALVES | glute_max abs | HAMS ANKLE", "tuck_jump"),
        Pattern("delt_front delt_side | serratus OBLIQUES CALVES | TRICEPS CUFF TRUNK", "shadow_boxing"),
        Pattern("CALVES | ANKLE GRIP | QUADS delt_side TRUNK", "jump_rope"),
        // Sit-ups of Free Flow
        Pattern("abs HIPFLEX | OBLIQUES | transversus scm", "flow_sit_up"),
        // --- stretches and mobility (Mobility says what they open): no work for a muscle, only a quiet trunk ---
        Pattern("| | transversus",
            "hip_flexor_stretch", "couch_stretch", "forward_fold", "deep_squat_hold", "calf_stretch", "knee_hug", "downward_dog", "cobra_stretch", "child_pose",
            "seated_shoulder_stretch", "wall_shoulder_stretch", "wrist_rock", "rock_back", "dog_to_plank", "squat_to_stand", "leg_swing", "hip_hinge", "arm_sweep"),
    )

    private val byExercise: Map<String, Map<String, Double>> =
        patterns.flatMap { p -> load(p.muscles).let { m -> p.ids.map { it to m } } }.toMap()

    /** For moves the athlete added: only the parts of the body are known. */
    private val byPart: Map<Muscle, String> = mapOf(
        Muscle.CHEST to "CHEST pec_upper", Muscle.BACK to "lats trap_middle rhomboids", Muscle.SHOULDERS to "delt_front delt_side",
        Muscle.BICEPS to "BICEPS brachialis", Muscle.TRICEPS to "TRICEPS", Muscle.FOREARMS to "GRIP", Muscle.ABS to "abs",
        Muscle.OBLIQUES to "OBLIQUES", Muscle.LOWER_BACK to "ERECTORS", Muscle.GLUTES to "glute_max", Muscle.QUADS to "QUADS",
        Muscle.HAMSTRINGS to "HAMS", Muscle.CALVES to "CALVES", Muscle.FULL_BODY to "QUADS glute_max CHEST abs CALVES",
    )

    fun of(id: String): Map<String, Double> = byExercise[id].orEmpty()

    fun of(x: Exercise): Map<String, Double> = byExercise[x.id] ?: load("${x.muscles.joinToString(" ") { byPart.getValue(it) }} | | ")

    /** The library's moves that work [muscle], the ones made for it first, then from easy to hard. */
    fun movesFor(muscle: String): List<Pair<Exercise, Double>> =
        ExerciseCatalog.builtIn.mapNotNull { x -> of(x.id)[muscle]?.let { x to it } }
            .sortedWith(compareByDescending<Pair<Exercise, Double>> { it.second }.thenBy { (x, _) -> of(x.id).values.count { it == MAIN } }.thenBy { it.first.level })

    /** 0: nothing in common, 1: the same muscles in the same roles. */
    fun alike(a: Map<String, Double>, b: Map<String, Double>): Double =
        (a.keys + b.keys).let { all -> all.sumOf { minOf(a[it] ?: 0.0, b[it] ?: 0.0) } / all.sumOf { maxOf(a[it] ?: 0.0, b[it] ?: 0.0) } }

    internal val listed: List<String> = patterns.flatMap { it.ids.toList() }
}
