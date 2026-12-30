package com.esf.calisthenics.core.model

import kotlinx.serialization.Serializable

/**
 * Everything about engagement and purchases, kept in its own file (growth.json) so the athlete profile
 * stays exactly as it was. Purchases themselves are owned by the store (Google Play); [pro] is only a
 * cache of the last answer so the app works offline.
 */
@Serializable
data class GrowthState(
    val gems: Int = 0,
    val streakFreezes: Int = 1,
    /** Days (epoch day) a freeze protected the streak. */
    val frozenDays: List<Long> = emptyList(),
    /** Rewarded videos watched: epoch day → count (only today's is kept). */
    val adsDay: Long = 0,
    val adsToday: Int = 0,
    val owned: List<String> = emptyList(),
    val equippedAura: String? = null,
    val equippedFrame: String? = null,
    val pro: ProEntitlement? = null,
    /** Event Organizer Pass, next to any plan. */
    val pass: ProEntitlement? = null,
    /** Season rewards claimed: "season:track:level", e.g. "2026-12:free:3". */
    val claimed: List<String> = emptyList(),
    /** Weekly challenge bests: week index → score. */
    val weekly: Map<Long, Int> = emptyMap(),
    val crew: Crew? = null,
    val sentChallenges: Int = 0,
    val inbox: List<ChallengeInvite> = emptyList(),
    /** Camera verifications started per ISO week (free users get one a week). */
    val verifyWeek: Long = 0,
    val verifiesThisWeek: Int = 0,
    val attempts: List<OfficialAttempt> = emptyList(),
    val story: StoryState = StoryState(),
    /** Days (epoch day) the app was opened, newest last. Kept on the phone, for the training personality. */
    val openDays: List<Long> = emptyList(),
    /** Events made or joined by the athlete, newest first (see OwnEvents). */
    val ownEvents: List<OwnEvent> = emptyList(),
    /** Where the athlete looks for places and groups, typed by them. Empty: around the phone (see NearYou). */
    val city: String = "",
    /** Places to train they saved, newest first. */
    val spots: List<Spot> = emptyList(),
    /** The sets of the saved Free Flow trainings, newest training first (see FlowHistory). */
    val flow: List<FlowLog> = emptyList(),
    /** What they want from their muscles (see NextMove). */
    val focus: MuscleFocus = MuscleFocus(),
    /** Who they follow, as their last links said (see Friends). */
    val friends: List<Friend> = emptyList(),
    /** What the companion remembers (see Kairo). */
    val kairo: KairoState = KairoState(),
    /** The file for a sponsor (see AthleteProjects). Null: never opened. */
    val project: AthleteProject? = null,
    /** Matches made or judged on this phone, newest first (see Arena). */
    val matches: List<Match> = emptyList(),
    /** The athlete's own results, handed over by judges. */
    val matchResults: List<MatchResult> = emptyList(),
    /** Passports seen before: number to key. The same number with another key is somebody else. */
    val knownKeys: Map<String, String> = emptyMap(),
    /** Sets the phone counted and what the athlete made of them, newest first (see CountBook). */
    val counts: List<CountCheck> = emptyList(),
    /** Ten seconds of one hold a day, for a year (see YearHolds). Null: never started. */
    val yearHold: YearHold? = null,
    /** The goal with a day they are training for, and the ones behind them, newest first (see TrainingArcs). */
    val arc: TrainingArc? = null,
    val pastArcs: List<TrainingArc> = emptyList(),
    /** Marks in the notebook of comebacks at the last look, so that new ones are drawn in. */
    val comebacksSeen: Int = 0,
)

@Serializable
data class ProEntitlement(
    val productId: String,
    val expiresAtMillis: Long?,
    val trial: Boolean = false,
    /** "play" for Google Play, "code" for an unlock code, "debug" for the fake store in debug builds. */
    val source: String = "play",
    val orderId: String? = null,
    /** The unlock code itself, checked again at every start. */
    val code: String? = null,
)

@Serializable
data class Crew(
    val name: String,
    val code: String,
    val members: List<CrewMember> = emptyList(),
    val createdAtMillis: Long = 0,
    /** Taken off the board on this phone, as [CrewMember.id]. */
    val removed: List<String> = emptyList(),
)

@Serializable
data class CrewMember(
    val name: String,
    val elo: Int,
    val tier: Tier,
    /** Their best in the weekly challenge of [week]. */
    val weeklyScore: Int = 0,
    /** The same as [Friend.id]. Empty: written down by name in an older version. */
    val id: String = "",
    val week: Long = 0,
    /** Trainings done in [week]. */
    val trainings: Int = 0,
    val sentAtMillis: Long = 0,
    /** The phone this line comes from, and its signature, so that others can pass the line on but not change it. */
    val key: String = "",
    val seal: String = "",
)

/** A challenge received through a link from a friend. */
@Serializable
data class ChallengeInvite(
    val from: String,
    val elo: Int,
    val tier: Tier,
    val challengeId: String,
    val score: Int,
    val receivedAtMillis: Long,
    val beaten: Boolean = false,
    /** The phone that sent it. Empty: not signed. */
    val key: String = "",
)

/** Witness / timekeeper of an Official Record Attempt. Stored on the phone only. */
@Serializable
data class Witness(val name: String, val contact: String, val role: String = "Witness")

/** Evidence of an Official Record Attempt, ready to send with a record application. */
@Serializable
data class OfficialAttempt(
    val id: String,
    val recordId: String,
    val recordName: String,
    val athleteName: String,
    val startedAtMillis: Long,
    val durationSeconds: Int,
    val result: Double,
    val unit: String,
    val location: String,
    val witnesses: List<Witness>,
    val timekeeper: Witness,
    /** Time-stamped log: "00:12 rep 10", "01:00 judge: depth ok". */
    val log: List<String>,
    /** Path of the uncut video inside the app's storage, if one was recorded. */
    val videoPath: String? = null,
    /** SHA-256 of the video file, so any later edit can be detected. */
    val videoSha256: String? = null,
    val device: String = "",
    val appVersion: String = "",
)
