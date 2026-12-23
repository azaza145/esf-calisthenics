package com.esf.calisthenics.core.domain.xp

import com.esf.calisthenics.core.model.Circuit
import kotlin.math.roundToInt

data class XpBreakdown(
    val performance: Int,
    val completionBonus: Int,
    val streakBonus: Int,
    val personalRecordBonus: Int,
    /** Negative: half the XP is removed from a suspicious (too fast) session. */
    val suspiciousPenalty: Int = 0,
) {
    val total: Int get() = performance + completionBonus + streakBonus + personalRecordBonus + suspiciousPenalty

    fun halved(): XpBreakdown = copy(suspiciousPenalty = -((total + 1) / 2))
}

data class LevelProgress(val level: Int, val xpIntoLevel: Long, val xpForNextLevel: Long) {
    val fraction: Float get() = if (xpForNextLevel == 0L) 1f else xpIntoLevel.toFloat() / xpForNextLevel
}

/**
 * XP after a workout:
 *   performance  = circuit base XP × completion (capped at 150%)
 *   completion   = +25% of base when the full target is done
 *   streak       = +5% per consecutive training day, max +50%
 *   record       = +50 flat for beating your best completion on that circuit type
 *   suspicious   = the whole total is halved (session under 50% of its estimated time at 100%+)
 * completion here is the effective completion (completion × time factor).
 *
 * Circuit base XP = tier base (100 / 150 / 220 / 300) × mode multiplier (Hybrid ×1.2).
 * Levels: going from level L to L+1 costs 100 + 40 × (L − 1) XP.
 */
object XpEngine {
    const val MAX_COMPLETION = 1.5
    const val PR_BONUS = 50
    const val MAX_STREAK_DAYS = 10

    fun workoutXp(circuit: Circuit, completion: Double, streakDays: Int, isPersonalRecord: Boolean): XpBreakdown {
        val c = completion.coerceIn(0.0, MAX_COMPLETION)
        val performance = (circuit.baseXp * c).roundToInt()
        val completionBonus = if (c >= 1.0) (circuit.baseXp * 0.25).roundToInt() else 0
        val streakPct = 0.05 * streakDays.coerceIn(0, MAX_STREAK_DAYS)
        val streakBonus = ((performance + completionBonus) * streakPct).roundToInt()
        return XpBreakdown(performance, completionBonus, streakBonus, if (isPersonalRecord) PR_BONUS else 0)
    }

    fun xpToAdvance(level: Int): Long = 100L + 40L * (level - 1)

    fun totalXpForLevel(level: Int): Long = (1 until level).sumOf { xpToAdvance(it) }

    fun progress(totalXp: Long): LevelProgress {
        var level = 1
        var remaining = totalXp
        while (remaining >= xpToAdvance(level)) {
            remaining -= xpToAdvance(level)
            level++
        }
        return LevelProgress(level, remaining, xpToAdvance(level))
    }
}
