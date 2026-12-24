package com.esf.calisthenics.core.domain.skills

import com.esf.calisthenics.core.domain.OpenEdition
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Skill

sealed interface SkillStatus {
    data object Unlocked : SkillStatus
    data object Available : SkillStatus
    /** Shown as "???": the athlete is not allowed to see it yet. */
    data object Hidden : SkillStatus
    data class Locked(val reasons: List<String>) : SkillStatus
}

object SkillEngine {

    fun status(skill: Skill, athlete: Athlete): SkillStatus {
        if (athlete.hasSkill(skill.id)) return SkillStatus.Unlocked
        if (OpenEdition.on) return SkillStatus.Available
        if (skill.hiddenUntilEligible && athlete.tier < skill.minTier) return SkillStatus.Hidden
        val reasons = buildList {
            if (athlete.tier < skill.minTier) add("Reach ${skill.minTier.displayName} tier")
            if (athlete.rating < skill.minRating) add("Reach ${skill.minRating} Elo")
            skill.prerequisites.filterNot(athlete::hasSkill).forEach { add("Unlock ${SkillCatalog.byId(it).name}") }
        }
        return if (reasons.isEmpty()) SkillStatus.Available else SkillStatus.Locked(reasons)
    }

    sealed interface ClaimResult {
        data class Success(val xp: Int) : ClaimResult
        data class Rejected(val reason: String) : ClaimResult
    }

    fun validateClaim(skill: Skill, athlete: Athlete, value: Int, proofNote: String?): ClaimResult {
        when (val s = status(skill, athlete)) {
            SkillStatus.Unlocked -> return ClaimResult.Rejected("Already unlocked")
            SkillStatus.Hidden -> return ClaimResult.Rejected("This skill has not been revealed to you yet")
            is SkillStatus.Locked -> return ClaimResult.Rejected(s.reasons.joinToString())
            SkillStatus.Available -> Unit
        }
        if (value < skill.target) return ClaimResult.Rejected("Need ${skill.requirement.lowercase()}")
        if (skill.requiresVideoProof && proofNote.isNullOrBlank()) {
            return ClaimResult.Rejected("Record the proof clip first")
        }
        return ClaimResult.Success(skill.rarity.xpReward)
    }
}
