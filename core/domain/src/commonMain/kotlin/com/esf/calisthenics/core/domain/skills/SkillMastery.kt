package com.esf.calisthenics.core.domain.skills

import com.esf.calisthenics.core.domain.records.WorldRecords
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Skill

/** Mastery grades: a skill is not just unlocked, it is held longer / repeated more over time. */
enum class MasteryGrade(val displayName: String, val xpReward: Int) {
    NONE("Not unlocked", 0),
    UNLOCKED("Unlocked", 0),
    BRONZE("Bronze", 100),
    SILVER("Silver", 250),
    GOLD("Gold", 500),
    WORLD_CLASS("World-class", 2_000),
    LEGENDARY("Legendary", 10_000);

    fun next(): MasteryGrade? = entries.getOrNull(ordinal + 1)
}

data class SkillMasteryState(
    val skill: Skill,
    /** Best measured value (hold seconds or reps), 0 before unlock. */
    val best: Int,
    val grade: MasteryGrade,
    /** Value needed for the next grade, null at the top. */
    val nextThreshold: Int?,
    /** 0..1 progress from the current grade's threshold to the next one. */
    val progress: Float,
    val recordValue: Double?,
)

/**
 * Grades for a skill with target T (its unlock requirement):
 *   Unlocked = T, Bronze = 2T, Silver = 4T, Gold = 6T,
 *   World-class = 75% of the matching world record, Legendary = 100% of it (only skills with a record).
 */
object SkillMastery {
    fun thresholds(skill: Skill): List<Pair<MasteryGrade, Int>> {
        val t = skill.target
        val base = listOf(MasteryGrade.UNLOCKED to t, MasteryGrade.BRONZE to 2 * t, MasteryGrade.SILVER to 4 * t, MasteryGrade.GOLD to 6 * t)
        val record = WorldRecords.find(WorldRecords.forSkill(skill.id)) ?: return base
        val wc = kotlin.math.ceil(record.value * 0.75).toInt().coerceAtLeast(6 * t + 1)
        val legend = kotlin.math.ceil(record.value).toInt().coerceAtLeast(wc + 1)
        return base + listOf(MasteryGrade.WORLD_CLASS to wc, MasteryGrade.LEGENDARY to legend)
    }

    fun best(skillId: String, athlete: Athlete): Int {
        val unlock = athlete.unlockedSkills.firstOrNull { it.skillId == skillId }?.value ?: 0
        val attempts = athlete.performances.filter { it.skillId == skillId }.maxOfOrNull { it.value.toInt() } ?: 0
        return maxOf(unlock, attempts)
    }

    fun gradeFor(skill: Skill, unlocked: Boolean, best: Int): MasteryGrade {
        if (!unlocked) return MasteryGrade.NONE
        var grade = MasteryGrade.UNLOCKED
        for ((g, v) in thresholds(skill)) if (best >= v) grade = g else break
        return grade
    }

    fun state(skill: Skill, athlete: Athlete): SkillMasteryState {
        val unlocked = athlete.hasSkill(skill.id)
        val best = best(skill.id, athlete)
        val grade = gradeFor(skill, unlocked, best)
        val th = thresholds(skill)
        val next = th.firstOrNull { it.first.ordinal > grade.ordinal }?.second
        val current = th.lastOrNull { it.first.ordinal <= grade.ordinal }?.second ?: 0
        val progress = when {
            next == null -> 1f
            !unlocked -> (best.toFloat() / skill.target).coerceIn(0f, 1f)
            else -> ((best - current).toFloat() / (next - current)).coerceIn(0f, 1f)
        }
        return SkillMasteryState(skill, best, grade, if (unlocked) next else skill.target, progress, WorldRecords.find(WorldRecords.forSkill(skill.id))?.value)
    }

    /** XP for every grade above [from] up to [to] (grades can be skipped in one big attempt). */
    fun xpBetween(from: MasteryGrade, to: MasteryGrade): Int =
        MasteryGrade.entries.filter { it.ordinal > from.ordinal && it.ordinal <= to.ordinal }.sumOf { it.xpReward }
}
