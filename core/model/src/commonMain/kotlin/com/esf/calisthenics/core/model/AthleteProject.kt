package com.esf.calisthenics.core.model

import kotlinx.serialization.Serializable

/** What the athlete works for, what it costs and who helped: a file they can show to a sponsor. Stays on the phone until they share it. */
@Serializable
data class AthleteProject(
    /** The skill they train for. */
    val goal: String? = null,
    /** In the athlete's own words. */
    val about: String = "",
    val costs: List<ProjectCost> = emptyList(),
    /** What was given and what it was spent on, with the same rules as an event's accounts. */
    val book: SponsorBook = SponsorBook(),
    /** For an athlete under 18: a parent or guardian agreed that this file is shown. */
    val guardianAgreed: Boolean = false,
)

/** [cents]: in hundredths of the currency of the accounts. */
@Serializable
data class ProjectCost(val what: String, val cents: Long)
