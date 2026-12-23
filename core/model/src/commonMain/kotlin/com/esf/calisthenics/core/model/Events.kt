package com.esf.calisthenics.core.model

import kotlinx.serialization.Serializable

/** Weekly battle event formats. A score is the raw result, or the sum of test scores (0..100 each) for multi-test events. */
enum class EventKind(val title: String, val description: String, val tests: List<AssessmentTest>) {
    PULL_UP_CLASH("Pull-up Clash", "Max strict pull-ups. Most reps wins the match.", listOf(AssessmentTest.PULL_UPS)),
    BURPEE_INFERNO("Burpee Inferno", "As many burpees as possible in 3:00.", listOf(AssessmentTest.BURPEES_3MIN)),
    HOLD_WARS("Hold Wars", "Longest L-sit hold wins.", listOf(AssessmentTest.L_SIT)),
    HYBRID_GAUNTLET(
        "Hybrid Gauntlet",
        "Max push-ups, then burpees in 3:00. Each is scored 0–100 and the sum wins.",
        listOf(AssessmentTest.PUSH_UPS, AssessmentTest.BURPEES_3MIN),
    ),
}

enum class EventStatus(val displayName: String) {
    OPEN("Open"),
    IN_PROGRESS("In progress"),
    ELIMINATED("Eliminated"),
    RUNNER_UP("Runner-up"),
    CHAMPION("Champion"),
}

@Serializable
data class EventParticipant(
    val id: String,
    val name: String,
    val rating: Int,
    val seed: Int,
    val isYou: Boolean = false,
)

/** One bracket match. [round] 0 = quarter-finals, 1 = semi-finals, 2 = final. */
@Serializable
data class EventMatch(
    val round: Int,
    val slot: Int,
    val a: EventParticipant,
    val b: EventParticipant,
    val scoreA: Double? = null,
    val scoreB: Double? = null,
    val winnerId: String? = null,
) {
    val played: Boolean get() = winnerId != null
    fun involves(id: String) = a.id == id || b.id == id
}

/** The athlete's entry in one event division (event + week + tier). */
@Serializable
data class EventRun(
    val key: String,
    val kind: EventKind,
    val week: Int,
    val year: Int,
    val tier: Tier,
    val matches: List<EventMatch>,
    val status: EventStatus,
    val xpEarned: Int = 0,
    val ratingBefore: Int,
    val ratingAfter: Int,
    val startedAtMillis: Long,
)
