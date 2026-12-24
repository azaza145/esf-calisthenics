package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.growth.Cosmetics
import com.esf.calisthenics.core.domain.growth.StreakGuard
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.GrowthState

/**
 * The owner's personal build ("ESF Open", build type `open`): nothing waits for a level, a test, gems or a season.
 * The athlete's own tier, Elo and results stay real, so workouts keep their right difficulty. Off in every other
 * build; it has its own application id and never goes to Google Play.
 */
object OpenEdition {
    const val GEMS = 10_000
    private const val KEY = "open-edition"

    /** Set once, at app start. */
    var on: Boolean = false

    /** Ranking, duels and events normally wait for a level proven in a live test. */
    fun canCompete(a: Athlete): Boolean = on || a.verified

    /** Every shop item, and gems once so that spent ones stay spent. */
    fun stock(g: GrowthState): GrowthState {
        val items = g.copy(owned = (g.owned + Cosmetics.all.map { it.id }).distinct())
        return if (KEY in g.claimed) items
        else items.copy(gems = g.gems + GEMS, streakFreezes = StreakGuard.MAX_FREEZES, claimed = g.claimed + KEY)
    }
}
