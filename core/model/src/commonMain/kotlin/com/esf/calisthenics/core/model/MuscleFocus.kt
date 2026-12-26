package com.esf.calisthenics.core.model

import kotlinx.serialization.Serializable

/** What the athlete wants from their muscles. It decides the repetitions and rests that Next Move proposes. */
enum class BodyGoal(val title: String, val detail: String) {
    STRONGER("Stronger", "Hard moves, few reps, long rests"),
    BIGGER("Bigger", "Medium reps close to your limit"),
    LONGER("Last longer", "Many reps, short rests"),
    CONTROL("Better control", "Slow, light reps where you feel the muscle"),
}

/** The athlete's choices for Next Move. */
@Serializable
data class MuscleFocus(
    val goal: BodyGoal = BodyGoal.STRONGER,
    /** Muscles they chose to bring forward (ids of the atlas), at most a few. */
    val muscles: List<String> = emptyList(),
    /** The skill they train for (see SkillCatalog). Null: a body in balance. */
    val skill: String? = null,
)
