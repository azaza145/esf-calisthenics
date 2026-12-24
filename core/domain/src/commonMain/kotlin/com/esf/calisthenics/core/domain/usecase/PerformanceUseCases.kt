package com.esf.calisthenics.core.domain.usecase

import com.esf.calisthenics.core.domain.records.Ladder
import com.esf.calisthenics.core.domain.records.LadderLevel
import com.esf.calisthenics.core.domain.records.WorldRecords
import com.esf.calisthenics.core.domain.repository.AthleteRepository
import com.esf.calisthenics.core.domain.repository.Clock
import com.esf.calisthenics.core.domain.skills.MasteryGrade
import com.esf.calisthenics.core.domain.skills.SkillCatalog
import com.esf.calisthenics.core.domain.skills.SkillMastery
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.AvatarPrefs
import com.esf.calisthenics.core.model.PerformanceEntry
import com.esf.calisthenics.core.model.PerformanceSource

data class RecordAttemptOutcome(
    val recordId: String,
    val value: Double,
    val previousBest: Double?,
    val newBest: Boolean,
    val levelBefore: LadderLevel?,
    val levelAfter: LadderLevel,
    val percent: Double,
)

/** A live (or, for 1 h+ formats, typed-in) attempt at a world-record format. */
class RecordAttemptUseCase(private val athletes: AthleteRepository, private val clock: Clock) {
    suspend operator fun invoke(recordId: String, value: Double, elapsedSeconds: Int?, selfReported: Boolean): RecordAttemptOutcome {
        val a = requireNotNull(athletes.current()) { "No athlete" }
        val record = WorldRecords.byId(recordId)
        val before = Ladder.personalBests(a)[recordId]?.value
        val entry = PerformanceEntry(
            recordId = recordId, value = value, elapsedSeconds = elapsedSeconds, atMillis = clock.nowMillis(),
            source = PerformanceSource.RECORD_ATTEMPT, selfReported = selfReported || !record.liveAttempt,
        )
        athletes.save(a.copy(performances = listOf(entry) + a.performances))
        val best = maxOf(before ?: 0.0, value)
        return RecordAttemptOutcome(
            recordId, value, before, before == null || value > before,
            before?.let { LadderLevel.of(Ladder.percent(it, record.value)) },
            LadderLevel.of(Ladder.percent(best, record.value)),
            Ladder.percent(best, record.value),
        )
    }
}

data class SkillAttemptOutcome(
    val skillId: String,
    val value: Int,
    val previousBest: Int,
    val gradeBefore: MasteryGrade,
    val gradeAfter: MasteryGrade,
    val xp: Int,
)

/** Rewards every mastery grade reached for the first time; returns the updated athlete and the XP given. */
object MasteryRewards {
    fun apply(athlete: Athlete, skillId: String): Pair<Athlete, Int> {
        val skill = SkillCatalog.byId(skillId)
        val grade = SkillMastery.state(skill, athlete).grade
        val rewarded = MasteryGrade.entries[athlete.skillGrades[skillId] ?: MasteryGrade.UNLOCKED.ordinal]
        if (grade <= rewarded) return athlete to 0
        val xp = SkillMastery.xpBetween(rewarded, grade)
        return athlete.copy(totalXp = athlete.totalXp + xp, skillGrades = athlete.skillGrades + (skillId to grade.ordinal)) to xp
    }
}

/** A new attempt on an unlocked skill (stopwatch for holds, tap counter for reps). */
class LogSkillAttemptUseCase(private val athletes: AthleteRepository, private val clock: Clock) {
    suspend operator fun invoke(skillId: String, value: Int, measuredLive: Boolean = true): SkillAttemptOutcome {
        val a = requireNotNull(athletes.current()) { "No athlete" }
        check(a.hasSkill(skillId)) { "Unlock the skill first" }
        val skill = SkillCatalog.byId(skillId)
        val before = SkillMastery.state(skill, a)
        val entry = PerformanceEntry(
            recordId = WorldRecords.forSkill(skillId), skillId = skillId, value = value.toDouble(),
            atMillis = clock.nowMillis(), source = PerformanceSource.SKILL, selfReported = !measuredLive,
        )
        val (updated, xp) = MasteryRewards.apply(a.copy(performances = listOf(entry) + a.performances), skillId)
        athletes.save(updated)
        return SkillAttemptOutcome(skillId, value, before.best, before.grade, SkillMastery.state(skill, updated).grade, xp)
    }
}

class SavePrefsUseCase(private val athletes: AthleteRepository) {
    /** [body]: null keeps what is saved. [settled]: false while the numbers are still being chosen. */
    suspend operator fun invoke(prefs: AvatarPrefs, body: com.esf.calisthenics.core.model.BodyProfile? = null, settled: Boolean = true) {
        val a = athletes.current() ?: return
        // The first weight we learn is taken as the weight of the level test that is already there.
        val known = body?.copy(testedWeightKg = a.body?.testedWeightKg ?: body.weightKg.takeIf { settled && a.isAssessed })
        athletes.save(a.copy(prefs = prefs, body = known ?: a.body))
    }
}

/** Remembers the look the athlete has seen, so a change can be announced once. */
class AcknowledgeLookUseCase(private val athletes: AthleteRepository) {
    suspend operator fun invoke(signature: String) {
        val a = athletes.current() ?: return
        if (a.lookSignature != signature) athletes.save(a.copy(lookSignature = signature))
    }
}

/** Performance entries for results that measure the same thing as a world record. */
object PerformanceLog {
    fun forTests(
        raws: Map<com.esf.calisthenics.core.model.AssessmentTest, Double>,
        at: Long,
        source: PerformanceSource,
        selfReported: Boolean,
    ): List<PerformanceEntry> = raws.mapNotNull { (t, v) ->
        WorldRecords.forTest(t)?.let { PerformanceEntry(recordId = it, value = v, atMillis = at, source = source, selfReported = selfReported) }
    }
}
