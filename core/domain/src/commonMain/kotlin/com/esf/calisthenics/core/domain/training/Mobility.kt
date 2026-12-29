package com.esf.calisthenics.core.domain.training

import com.esf.calisthenics.core.model.Exercise

/**
 * Stretches and moves that open the joints. They are in the library like every exercise, but they build no strength: Next Move does not
 * count them as work for a muscle, they give no match points and they are not a skill to master.
 */
object Mobility {
    /** What each one opens, the muscle it is made for first. General anatomy, like the texts of the muscles. */
    private val opens: Map<String, List<String>> = mapOf(
        // Held
        "hip_flexor_stretch" to "psoas iliacus rectus_femoris tfl",
        "couch_stretch" to "rectus_femoris vastus_lateralis vastus_medialis vastus_intermedius sartorius psoas iliacus",
        "forward_fold" to "semitendinosus semimembranosus biceps_femoris_long biceps_femoris_short gracilis longissimus iliocostalis spinalis multifidus",
        "downward_dog" to "semitendinosus semimembranosus biceps_femoris_long calf_inner calf_outer plantaris lats teres_major",
        "cobra_stretch" to "abs external_oblique internal_oblique psoas",
        "deep_squat_hold" to "soleus tibialis_posterior toe_flexors adductor_magnus adductor_brevis",
        "calf_stretch" to "calf_inner calf_outer soleus plantaris",
        "child_pose" to "lats teres_major iliocostalis longissimus quadratus_lumborum",
        "seated_shoulder_stretch" to "delt_front pec_upper biceps_long biceps_short coracobrachialis pec_minor",
        "wall_shoulder_stretch" to "lats teres_major pec_middle pec_lower triceps_long subscapularis",
        "knee_hug" to "glute_max multifidus longissimus piriformis glute_med",
        // Moved
        "wrist_rock" to "flexor_carpi_radialis flexor_carpi_ulnaris palmaris finger_flexors deep_finger_flexors pronator_teres hand",
        "rock_back" to "adductor_longus adductor_brevis adductor_magnus pectineus glute_max lats",
        "dog_to_plank" to "semitendinosus semimembranosus biceps_femoris_long calf_inner calf_outer lats",
        "squat_to_stand" to "semitendinosus semimembranosus biceps_femoris_long adductor_magnus soleus",
        "leg_swing" to "semitendinosus semimembranosus biceps_femoris_long psoas iliacus",
        "hip_hinge" to "semitendinosus semimembranosus biceps_femoris_long glute_max",
        "arm_sweep" to "lats pec_middle pec_lower teres_major delt_front subscapularis",
    ).mapValues { it.value.split(' ') }

    val ids: Set<String> get() = opens.keys

    fun has(id: String): Boolean = id in opens

    /** The muscles that [id] opens, the main one first. */
    fun muscles(id: String): List<String> = opens[id].orEmpty()

    /** The stretch made for [muscle], or null when there is none in the library. */
    fun stretchFor(muscle: String): Exercise? = opens.entries.filter { muscle in it.value }.minByOrNull { it.value.indexOf(muscle) }?.let { ExerciseCatalog.find(it.key) }
}
