package com.esf.calisthenics.core.model

import kotlinx.serialization.Serializable

@Serializable
data class WorkoutRecord(
    val id: String,
    val circuitName: String,
    val tier: Tier,
    val mode: CircuitMode,
    val completion: Double,
    val xpGained: Int,
    val ratingBefore: Int,
    val ratingAfter: Int,
    val atMillis: Long,
    /** Wall-clock length of the session. 0 for records written before timed sessions existed. */
    val elapsedSeconds: Int = 0,
    /** completion × time factor; null on old records (then [completion] is used). */
    val effectiveCompletion: Double? = null,
    val timeFactor: Double = 1.0,
    /** Finished in under half the estimated time at 100%+: no Elo change, XP halved. */
    val suspicious: Boolean = false,
    /** Per-exercise results of this session (empty on records written before v3). */
    val items: List<ExerciseLog> = emptyList(),
    /** Self-built circuit: XP only, not a rated game. */
    val custom: Boolean = false,
    /** Set when the session was a gate (see Gates). */
    val gateId: String? = null,
    /** The real rest between two sets, and the planned one, in seconds. Null when the phone didn't count two sets in a row. */
    val restSeconds: Int? = null,
    val restPlanned: Int? = null,
) {
    val effective: Double get() = effectiveCompletion ?: completion
}

enum class DuelOutcome(val score: Double) { WIN(1.0), DRAW(0.5), LOSS(0.0) }

@Serializable
data class DuelRecord(
    val rivalId: String,
    val rivalName: String,
    val test: AssessmentTest,
    val yourResult: Double,
    val rivalResult: Double,
    val outcome: DuelOutcome,
    val ratingBefore: Int,
    val ratingAfter: Int,
    val atMillis: Long,
)

@Serializable
data class SkillUnlock(
    val skillId: String,
    val value: Int,
    val proofNote: String? = null,
    val atMillis: Long,
)

@Serializable
data class Athlete(
    val id: String,
    val name: String,
    val assessment: AssessmentResult? = null,
    val tier: Tier = Tier.BEGINNER,
    val rating: Int = 1000,
    val peakRating: Int = 1000,
    val ratedGames: Int = 0,
    val totalXp: Long = 0,
    val streakDays: Int = 0,
    val lastWorkoutEpochDay: Long? = null,
    /** Completed sessions per "TIER:MODE", drives progressive overload. */
    val sessionsByCircuit: Map<String, Int> = emptyMap(),
    val unlockedSkills: List<SkillUnlock> = emptyList(),
    val workouts: List<WorkoutRecord> = emptyList(),
    val duels: List<DuelRecord> = emptyList(),
    /** False while [tier] only comes from the self-reported assessment. */
    val verified: Boolean = false,
    val verifiedAtMillis: Long? = null,
    /** Live verification results, kept for history. */
    val verification: AssessmentResult? = null,
    /** Auto-regulation per "TIER:MODE": scales the next circuit's targets (0.85..1.15). */
    val circuitMultipliers: Map<String, Double> = emptyMap(),
    val events: List<EventRun> = emptyList(),
    val badges: List<String> = emptyList(),
    /** Every live verification, oldest last: progression of the 7 tests over time. */
    val verifications: List<AssessmentResult> = emptyList(),
    /** Every measured performance on a world-record metric or a skill, newest first. */
    val performances: List<PerformanceEntry> = emptyList(),
    /** Highest mastery grade already rewarded per skill id (see SkillMastery). */
    val skillGrades: Map<String, Int> = emptyMap(),
    /** Null until the athlete designs their character: a unique one is generated from their id meanwhile. */
    val prefs: AvatarPrefs? = null,
    /** Signature of the avatar's look last time it was shown, to announce "Level up your look". */
    val lookSignature: String? = null,
    /** Conservative start: workout targets x this until verified (0.65 -> 1.0, ramps with easy sessions). */
    val startFactor: Double = 1.0,
    /** Open review flags as "TEST:FLAG": while any is open the athlete is off the leaderboard and events. */
    val reviewFlags: List<String> = emptyList(),
    /** Exercises the athlete added to the library. */
    val customExercises: List<Exercise> = emptyList(),
    /** Circuits the athlete built and saved. */
    val savedCircuits: List<Circuit> = emptyList(),
    /** Age, height and weight, when the athlete gave them. */
    val body: BodyProfile? = null,
    /** Equipment and added weight, once the athlete chose them. */
    val gear: GearProfile? = null,
    /** Breaks for an injury or an illness, oldest first (see Pauses). */
    val pauses: List<Pause> = emptyList(),
    /** Joints to go easy on, with the epoch day each one was chosen (see JointCare). */
    val sore: Map<SoreArea, Long> = emptyMap(),
    /** The training days they chose, oldest choice first (see TrainingDays). */
    val plans: List<TrainingPlan> = emptyList(),
    /** Training days moved to another day, oldest first. */
    val movedDays: List<MovedDay> = emptyList(),
    /** Their own photo for the passport and the profile. Null: the drawn portrait. */
    val photo: AthletePhoto? = null,
) {
    val underReview: Boolean get() = reviewFlags.isNotEmpty()
    val isAssessed: Boolean get() = assessment != null
    fun hasSkill(id: String): Boolean = unlockedSkills.any { it.skillId == id }
}

@Serializable
data class Rival(
    val id: String,
    val name: String,
    val country: String,
    val rating: Int,
    val ratedGames: Int,
    val tier: Tier,
)

/** One row of the leaderboard (rival or the athlete). */
data class LeaderboardEntry(
    val rank: Int,
    val id: String,
    val name: String,
    val country: String,
    val rating: Int,
    val tier: Tier,
    val isYou: Boolean,
)
