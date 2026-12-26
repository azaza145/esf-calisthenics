package com.esf.calisthenics.core.domain.story

import com.esf.calisthenics.core.domain.challenge.ConservativeStart
import com.esf.calisthenics.core.domain.training.BodyFit
import com.esf.calisthenics.core.domain.training.JointCare
import com.esf.calisthenics.core.domain.training.CircuitGenerator
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.BlockFormat
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.CircuitBlock
import com.esf.calisthenics.core.model.CircuitItem
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.Domain
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.WorkoutRecord

/** One gate: the same place and boss for everyone in a week, at one of four ranks. */
data class Gate(val id: String, val tier: Tier, val rank: String, val place: String, val boss: String, val circuit: Circuit)

/**
 * Dungeon workouts: two stages, then a boss fought over [BOSS_ROUNDS] short rounds of one move.
 *
 *  - Moves and targets come from the athlete's own Endurance circuit, so a gate adapts like any session.
 *  - Cleared = every target done, inside [TIME_LIMIT_SECONDS], in a session that was not flagged.
 *  - A gate is not a rated game (like self-built circuits): XP and gems, never Elo. Gems are paid once
 *    per gate; the gates change every week.
 */
object Gates {
    const val TIME_LIMIT_SECONDS = 30 * 60
    const val BOSS_ROUNDS = 5
    private const val PREFIX = "gate-"

    private data class Theme(val place: String, val boss: String, val bossDomain: Domain)

    private val themes = listOf(
        Theme("The Iron Vault", "The Stone Warden", Domain.PUSH),
        Theme("The Drowned Stairs", "The Tide Colossus", Domain.LEGS),
        Theme("The Ember Hall", "The Ash Runner", Domain.ENDURANCE),
        Theme("The Hollow Tower", "The Chain Keeper", Domain.PULL),
    )

    fun rank(tier: Tier): String = when (tier) { Tier.BEGINNER -> "E"; Tier.INTERMEDIATE -> "C"; Tier.ADVANCED -> "A"; Tier.LEGEND -> "S" }

    fun gems(tier: Tier): Int = 20 + 10 * tier.ordinal

    fun id(week: Long, tier: Tier) = "$PREFIX$week-${tier.name}"

    fun isGate(circuitId: String) = circuitId.startsWith(PREFIX)

    fun gate(a: Athlete, tier: Tier, week: Long): Gate {
        val theme = themes[week.mod(themes.size.toLong()).toInt()]
        val items = CircuitGenerator.generate(
            tier, CircuitMode.ENDURANCE, a.assessment, athleteTier = a.tier, adjust = ConservativeStart.factor(a),
            fit = BodyFit.of(a).copy(balance = false), gear = com.esf.calisthenics.core.domain.training.GearFit(a.gear),
            care = JointCare.of(a),
        ).blocks.single().items
        fun of(d: Domain): List<CircuitItem> = items.filter { it.exercise.domain == d }
        val id = id(week, tier)
        val blocks = listOf(
            CircuitBlock("Stage 1: The entrance", BlockFormat.CIRCUIT, 2, 30, of(Domain.ENDURANCE) + of(Domain.PUSH) + of(Domain.CORE).take(1)),
            CircuitBlock("Stage 2: The descent", BlockFormat.CIRCUIT, 3, 45, of(Domain.PULL) + of(Domain.LEGS) + of(Domain.CORE).drop(1)),
            CircuitBlock("Boss: ${theme.boss}", BlockFormat.CIRCUIT, BOSS_ROUNDS, 20, of(theme.bossDomain).ifEmpty { of(Domain.LEGS) }.take(1)),
        )
        val circuit = Circuit(
            id = id, name = "${rank(tier)}-rank gate: ${theme.place}", tier = tier, mode = CircuitMode.HYBRID, blocks = blocks,
            baseXp = tier.baseXp, rating = tier.circuitRating,
            estimatedMinutes = com.esf.calisthenics.core.domain.training.SessionScoring.let { s -> blocks.sumOf { s.estimatedSeconds(it) } / 60 },
            custom = true,
        )
        return Gate(id, tier, rank(tier), theme.place, theme.boss, circuit)
    }

    fun cleared(w: WorkoutRecord): Boolean =
        w.gateId != null && !w.suspicious && w.items.isNotEmpty() && w.items.all { it.total >= it.target } && w.elapsedSeconds in 1..TIME_LIMIT_SECONDS

    /** The best clear of a gate (fastest), or null. */
    fun bestClear(a: Athlete, gateId: String): WorkoutRecord? =
        a.workouts.filter { it.gateId == gateId && cleared(it) }.minByOrNull { it.elapsedSeconds }

    fun canClaim(a: Athlete, g: GrowthState, gateId: String): Boolean =
        gateId !in g.story.gatesClaimed && bestClear(a, gateId) != null

    fun claim(a: Athlete, g: GrowthState, gateId: String): GrowthState {
        if (!canClaim(a, g, gateId)) return g
        val tier = Tier.valueOf(gateId.substringAfterLast('-'))
        return g.copy(gems = g.gems + gems(tier), story = g.story.copy(gatesClaimed = g.story.gatesClaimed + gateId))
    }
}
