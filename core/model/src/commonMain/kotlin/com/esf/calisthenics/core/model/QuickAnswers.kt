package com.esf.calisthenics.core.model

import kotlinx.serialization.Serializable

/** The three quick questions of someone who wants to train before the level test (see QuickStart). Null: not answered yet. */
@Serializable
data class QuickAnswers(val pushUps: PushUps? = null, val pullUps: PullUps? = null, val plank: Plank? = null) {
    val complete: Boolean get() = pushUps != null && pullUps != null && plank != null

    /** [low] is the least it can mean, in repetitions or seconds. */
    enum class PushUps(val label: String, val low: Int) { NONE("None yet", 0), FEW("1 to 5", 1), SOME("6 to 15", 6), MANY("16 to 30", 16), LOTS("More than 30", 31) }
    enum class PullUps(val label: String, val low: Int) { NONE("None yet", 0), FEW("1 to 4", 1), SOME("5 to 10", 5), MANY("More than 10", 11) }
    enum class Plank(val label: String, val low: Int) { SHORT("Under 20 s", 0), MEDIUM("20 to 60 s", 20), LONG("Over a minute", 60) }
}
