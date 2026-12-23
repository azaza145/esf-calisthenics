package com.esf.calisthenics.core.domain.usecase

import com.esf.calisthenics.core.domain.repository.AthleteRepository
import com.esf.calisthenics.core.domain.repository.Clock
import com.esf.calisthenics.core.domain.skills.SkillCatalog
import com.esf.calisthenics.core.domain.skills.SkillEngine
import com.esf.calisthenics.core.model.SkillUnlock

class ClaimSkillUseCase(
    private val athletes: AthleteRepository,
    private val clock: Clock,
) {
    suspend operator fun invoke(skillId: String, value: Int, proofNote: String?): SkillEngine.ClaimResult {
        val athlete = requireNotNull(athletes.current()) { "No athlete" }
        val skill = SkillCatalog.byId(skillId)
        val result = SkillEngine.validateClaim(skill, athlete, value, proofNote)
        if (result is SkillEngine.ClaimResult.Success) {
            val now = clock.nowMillis()
            val entry = com.esf.calisthenics.core.model.PerformanceEntry(
                recordId = com.esf.calisthenics.core.domain.records.WorldRecords.forSkill(skillId), skillId = skillId,
                value = value.toDouble(), atMillis = now, source = com.esf.calisthenics.core.model.PerformanceSource.SKILL, selfReported = true,
            )
            val unlocked = athlete.copy(
                totalXp = athlete.totalXp + result.xp,
                unlockedSkills = athlete.unlockedSkills + SkillUnlock(skillId, value, proofNote?.trim(), now),
                performances = listOf(entry) + athlete.performances,
            )
            val (graded, gradeXp) = MasteryRewards.apply(unlocked, skillId)
            athletes.save(graded)
            return SkillEngine.ClaimResult.Success(result.xp + gradeXp)
        }
        return result
    }
}
