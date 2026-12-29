package com.esf.calisthenics.core.domain.body

/** A movement of a joint and the opposite one, with the muscles that make them. An empty [against]: the same muscles of the other side of the body. */
class JointAction(val forth: String, val with: List<String>, val back: String, val against: List<String>)

/** What a muscle does in one movement: who helps it (synergists) and who does the opposite (antagonists). */
data class MuscleRole(val action: String, val helpers: List<String>, val opposite: String, val against: List<String>)

/**
 * Which muscles work together and which work against each other. General anatomy, in a few words: only the muscles that move the joint
 * noticeably are named, and what they do can change with the position of the joint.
 */
object MuscleActions {
    private fun pair(forth: String, with: String, back: String, against: String) =
        JointAction(forth, with.split(' '), back, if (against.isEmpty()) emptyList() else against.split(' '))

    val all: List<JointAction> = listOf(
        pair("Closes the jaw", "masseter temporalis", "Opens the jaw", "pterygoids hyoids"),
        pair("Bends the neck forward", "scm scalenes deep_neck", "Lifts the head back", "splenius semispinalis suboccipitals trap_upper"),
        pair("Lifts the shoulder blade", "trap_upper levator_scapulae rhomboids", "Pulls the shoulder blade down", "trap_lower pec_minor subclavius"),
        pair("Pulls the shoulder blades together", "trap_middle rhomboids trap_lower", "Moves the shoulder blades apart", "serratus pec_minor"),
        pair("Lifts the arm forward", "delt_front pec_upper coracobrachialis biceps_long", "Pulls the arm down and back", "lats teres_major triceps_long delt_rear pec_lower"),
        pair("Lifts the arm to the side", "delt_side supraspinatus", "Pulls the arm to the body", "lats teres_major pec_middle pec_lower coracobrachialis"),
        pair("Brings the arm across the chest", "pec_middle pec_upper pec_lower delt_front", "Opens the arm backward", "delt_rear infraspinatus teres_minor"),
        pair("Turns the arm inward", "subscapularis pec_middle lats teres_major", "Turns the arm outward", "infraspinatus teres_minor delt_rear"),
        pair("Bends the elbow", "biceps_long biceps_short brachialis brachioradialis pronator_teres", "Straightens the elbow", "triceps_long triceps_lateral triceps_medial anconeus"),
        pair("Turns the palm up", "supinator biceps_long biceps_short", "Turns the palm down", "pronator_teres pronator_quadratus"),
        pair("Bends the wrist", "flexor_carpi_radialis flexor_carpi_ulnaris palmaris finger_flexors deep_finger_flexors", "Lifts the wrist", "extensor_carpi_radialis extensor_carpi_ulnaris finger_extensors"),
        pair("Closes the hand", "finger_flexors deep_finger_flexors hand", "Opens the hand", "finger_extensors thumb_long"),
        pair("Bends the trunk forward", "abs external_oblique internal_oblique", "Straightens the back", "longissimus iliocostalis spinalis multifidus"),
        pair("Bends the trunk to the side", "quadratus_lumborum external_oblique internal_oblique iliocostalis", "Bends it to the other side", ""),
        pair("Keeps the trunk firm", "transversus diaphragm pelvic_floor multifidus", "", ""),
        pair("Breathes in", "diaphragm intercostals scalenes serratus_posterior", "Pushes the air out", "transversus abs external_oblique internal_oblique"),
        pair("Lifts the knee", "psoas iliacus rectus_femoris tfl sartorius pectineus", "Pushes the hip straight", "glute_max semitendinosus semimembranosus biceps_femoris_long adductor_magnus"),
        pair("Moves the leg out", "glute_med glute_min tfl", "Pulls the leg in", "adductor_longus adductor_brevis adductor_magnus gracilis pectineus"),
        pair("Turns the thigh outward", "piriformis hip_rotators glute_max sartorius", "Turns the thigh inward", "glute_min tfl"),
        pair("Straightens the knee", "vastus_lateralis vastus_medialis vastus_intermedius rectus_femoris", "Bends the knee", "semitendinosus semimembranosus biceps_femoris_long biceps_femoris_short gracilis popliteus calf_inner calf_outer plantaris"),
        pair("Pushes the toes down", "calf_inner calf_outer soleus plantaris tibialis_posterior fibularis", "Lifts the foot", "tibialis_anterior toe_extensors"),
        pair("Turns the sole inward", "tibialis_posterior tibialis_anterior", "Turns the sole outward", "fibularis"),
        pair("Bends the toes", "toe_flexors foot", "Lifts the toes", "toe_extensors"),
    )

    fun of(muscle: String): List<MuscleRole> = all.mapNotNull { a ->
        when (muscle) {
            in a.with -> MuscleRole(a.forth, a.with - muscle, a.back, a.against)
            in a.against -> MuscleRole(a.back, a.against - muscle, a.forth, a.with)
            else -> null
        }
    }

    /** Some names have a comma, so a dot keeps them apart. */
    fun names(ids: List<String>): String = ids.joinToString(" · ") { Anatomy.of(it).name }
}
