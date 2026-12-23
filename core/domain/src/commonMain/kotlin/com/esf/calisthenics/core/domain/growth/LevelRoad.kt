package com.esf.calisthenics.core.domain.growth

import com.esf.calisthenics.core.domain.xp.XpEngine
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.GrowthState

/** What reaching one level gives, once. */
data class LevelReward(val level: Int, val gems: Int, val freeze: Boolean = false, val cosmetic: String? = null) {
    val label: String get() = listOfNotNull(
        "$gems gems", if (freeze) "1 streak freeze" else null, cosmetic?.let { Cosmetics.byId(it)?.name },
    ).joinToString(" + ")
}

/**
 * A stage lasts five levels. Higher stages ask for more in the daily quest and give more back. Nothing here changes
 * reps, scores or Elo, and it can't be bought: levels only come from XP.
 */
data class LevelStage(val index: Int, val name: String) {
    val fromLevel: Int get() = if (index == 0) 1 else index * LevelRoad.STAGE_LEVELS
    /** The daily quest grows by this share. */
    val questLoadPercent: Int get() = 5 * index
    val questGems: Int get() = 10 + 5 * index
    /** Off every gem price in the shop. */
    val discountPercent: Int get() = 5 * index
    /** Free camera-verified tests a week. */
    val freeTests: Int get() = Entitlements.FREE_VERIFIES_PER_WEEK + (if (index >= 2) 1 else 0) + (if (index >= 4) 1 else 0)
}

object LevelRoad {
    const val STAGE_LEVELS = 5
    const val LAST_REWARD = 30
    val stages = listOf("Newcomer", "Regular", "Bar athlete", "Iron core", "Gravity breaker", "Master", "Titan").mapIndexed(::LevelStage)

    fun level(a: Athlete): Int = XpEngine.progress(a.totalXp).level
    fun stage(level: Int): LevelStage = stages[(level / STAGE_LEVELS).coerceIn(0, stages.lastIndex)]
    fun stage(a: Athlete): LevelStage = stage(level(a))

    val rewards: List<LevelReward> = (2..LAST_REWARD).map { l ->
        when (l) {
            10 -> LevelReward(l, 100, cosmetic = "frame_ember")
            20 -> LevelReward(l, 200, cosmetic = "aura_blood")
            30 -> LevelReward(l, 400, cosmetic = "frame_titan")
            5, 15, 25 -> LevelReward(l, l * 8, freeze = true)
            else -> LevelReward(l, 15 + 3 * l)
        }
    }

    private fun key(level: Int) = "level:$level"
    fun claimed(g: GrowthState, r: LevelReward) = key(r.level) in g.claimed
    fun ready(a: Athlete, g: GrowthState): List<LevelReward> = level(a).let { now -> rewards.filter { it.level <= now && !claimed(g, it) } }

    /** Pays everything that is ready, each level once. */
    fun claimAll(a: Athlete, g: GrowthState): GrowthState = ready(a, g).fold(g) { s, r ->
        s.copy(
            claimed = s.claimed + key(r.level),
            gems = s.gems + r.gems,
            streakFreezes = if (r.freeze) (s.streakFreezes + 1).coerceAtMost(StreakGuard.MAX_FREEZES) else s.streakFreezes,
            owned = (s.owned + listOfNotNull(r.cosmetic)).distinct(),
        )
    }
}
