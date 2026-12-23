package com.esf.calisthenics.core.model

import kotlinx.serialization.Serializable

/** One day of the Daily Quest. Targets are fixed at the first logged set so they never move during the day. */
@Serializable
data class QuestDay(
    val day: Long,
    /** QuestMove name → target. */
    val targets: Map<String, Int>,
    /** QuestMove name → done so far (never above the target). */
    val done: Map<String, Int> = emptyMap(),
    val cleared: Boolean = false,
)

/** What the athlete did on one weekly case. */
@Serializable
data class CaseProgress(
    /** Suspect ids wrongly accused so far. */
    val wrong: List<String> = emptyList(),
    val solved: Boolean = false,
    val xp: Int = 0,
)

/** Daily Quest and Case Files, stored inside growth.json. */
@Serializable
data class StoryState(
    val quest: QuestDay? = null,
    val questStreak: Int = 0,
    val questsCleared: Int = 0,
    /** Epoch days of cleared quests, oldest first (the last 60 are kept). */
    val clearedDays: List<Long> = emptyList(),
    /** Week index → progress on that week's case. */
    val cases: Map<Long, CaseProgress> = emptyMap(),
    /** Gate ids whose gems were collected. */
    val gatesClaimed: List<String> = emptyList(),
) {
    val casesSolved: Int get() = cases.values.count { it.solved }
}
