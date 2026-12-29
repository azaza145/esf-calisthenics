package com.esf.calisthenics.core.model

import kotlinx.serialization.Serializable

/** A competition judged on one phone (see Arena). Points come from what the athletes do, by rules everybody can read; never Elo. */
@Serializable
data class Match(
    val id: String,
    val name: String,
    val organizer: String,
    /** The public key of the phone that made the match. */
    val organizerKey: String,
    val createdAtMillis: Long,
    /** Everyone does [moves] in that order. False: each athlete chooses their own. */
    val sameMoves: Boolean = true,
    /** Exercise ids, one for each set. */
    val moves: List<String> = emptyList(),
    /** Sets for each athlete, when they choose. */
    val sets: Int = 3,
    /** Longest rest between two sets that costs nothing. */
    val restSeconds: Int = 60,
    val players: List<MatchPlayer> = emptyList(),
    val done: List<MatchSet> = emptyList(),
    /** Everything the judge decided, oldest first. Each line holds the hash of the one before it. */
    val log: List<MatchLine> = emptyList(),
    val judge: String = "",
    /** The organizer's signed permission, when the judge is somebody else. */
    val access: String? = null,
    val closedAtMillis: Long? = null,
)

@Serializable
data class MatchPlayer(
    val id: String,
    val name: String,
    /** From their passport, when it was scanned. */
    val number: String? = null,
    val key: String? = null,
    val tier: Tier? = null,
)

enum class SetVerdict { WAITING, APPROVED, REJECTED }

@Serializable
data class MatchSet(
    val id: Int,
    val player: String,
    val exercise: String,
    /** Reps or seconds. */
    val amount: Int,
    val startedAtMillis: Long,
    val endedAtMillis: Long,
    /** Added weight. */
    val loadKg: Double = 0.0,
    /** "Camera", "Pocket", "Taps". */
    val counted: String = "",
    /** The judge's marks, in percent of the points. */
    val technique: Int = 100,
    val range: Int = 100,
    /** Points the judge added or took off, with [reason]. */
    val adjust: Int = 0,
    val reason: String = "",
    val verdict: SetVerdict = SetVerdict.WAITING,
)

@Serializable
data class MatchLine(val atMillis: Long, val by: String, val text: String, val hash: String)

/** What an athlete takes home from a match: signed by the judge's phone and kept in their passport. */
@Serializable
data class MatchResult(
    val matchId: String,
    val match: String,
    val points: Int,
    val rank: Int,
    val of: Int,
    val judge: String,
    val atMillis: Long,
    /** "pullup:8:32" or "weighted_pullup:8:43:10.0", one for each set: exercise, amount, points, added weight. */
    val sets: List<String> = emptyList(),
    /** The public key it was signed with, and the token itself, to be shown again. */
    val key: String = "",
    val token: String = "",
    /** Judged on the athlete's own phone. */
    val own: Boolean = false,
) {
    /** Somebody else judged it, and there was somebody to beat. */
    val proves: Boolean get() = !own && of > 1
}
