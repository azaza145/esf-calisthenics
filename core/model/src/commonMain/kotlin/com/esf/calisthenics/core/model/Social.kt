package com.esf.calisthenics.core.model

import kotlinx.serialization.Serializable

/** What a line of the feed is about. New kinds go last: links carry the position. */
@Serializable
enum class FeedKind { TRAINING, SKILL }

/** One thing somebody did. [value]: percent done for a training, reps or seconds for a skill. */
@Serializable
data class FeedItem(val kind: FeedKind, val title: String, val value: Int, val atMillis: Long, val xp: Int = 0)

/**
 * Somebody the athlete follows. All of it is what their last link said: there is no server, so it is as fresh as [sentAtMillis],
 * and nobody checked it.
 */
@Serializable
data class Friend(
    val id: String,
    val name: String,
    val tier: Tier,
    val elo: Int,
    val streak: Int = 0,
    /** Their best in the weekly challenge of [week]. */
    val week: Long = 0,
    val weekScore: Int = 0,
    val items: List<FeedItem> = emptyList(),
    val sentAtMillis: Long = 0,
    /** The phone their news comes from. Empty: it was never signed. */
    val key: String = "",
)
