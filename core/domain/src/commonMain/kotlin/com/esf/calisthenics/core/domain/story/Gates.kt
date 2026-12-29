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

/** The four opponents: each guards a place, and each has a picture. */
enum class Boss(val place: String, val title: String, val line: String, internal val domain: Domain) {
    WARDEN("The Iron Vault", "The Stone Warden", "It holds the last door open with its own arms, and has never let anyone through.", Domain.PUSH),
    COLOSSUS("The Drowned Stairs", "The Tide Colossus", "The water rose and it did not move. It waits below the stairs for legs that can climb them.", Domain.LEGS),
    RUNNER("The Ember Hall", "The Ash Runner", "It has run since the first fire. Every step costs it a piece, and still it runs.", Domain.ENDURANCE),
    KEEPER("The Hollow Tower", "The Chain Keeper", "Every chain of the tower ends in its hands. Pull harder than it does.", Domain.PULL),
}

/** What the athlete has done against one opponent. [weeksAway] 0: it is there this week. */
data class BossRecord(val boss: Boss, val wins: Int, val bestRank: String?, val fastestSeconds: Int?, val weeksAway: Int)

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

    fun boss(week: Long): Boss = Boss.entries[week.mod(Boss.entries.size)]

    /** The opponent of a gate, from its id. Null when the id is not one of a gate. */
    fun boss(gateId: String): Boss? {
        if (!isGate(gateId)) return null
        return boss(gateId.removePrefix(PREFIX).substringBeforeLast('-', "").toLongOrNull() ?: return null)
    }

    /** The four opponents, the one of this week first, with the gates cleared against each. */
    fun records(a: Athlete, week: Long): List<BossRecord> {
        val wins = a.workouts.filter { cleared(it) }.groupBy { boss(it.gateId!!) }
        return Boss.entries.indices.map { away ->
            val boss = boss(week + away)
            val won = wins[boss].orEmpty()
            val best = won.mapNotNull { w -> Tier.entries.find { it.name == w.gateId!!.substringAfterLast('-') } }.maxOrNull()
            BossRecord(boss, won.size, best?.let(::rank), won.minOfOrNull { it.elapsedSeconds }, away)
        }
    }

    fun rank(tier: Tier): String = when (tier) { Tier.BEGINNER -> "E"; Tier.INTERMEDIATE -> "C"; Tier.ADVANCED -> "A"; Tier.LEGEND -> "S" }

    fun gems(tier: Tier): Int = 20 + 10 * tier.ordinal

    fun id(week: Long, tier: Tier) = "$PREFIX$week-${tier.name}"

    fun isGate(circuitId: String) = circuitId.startsWith(PREFIX)

    fun gate(a: Athlete, tier: Tier, week: Long): Gate {
        val boss = boss(week)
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
            CircuitBlock("Boss: ${boss.title}", BlockFormat.CIRCUIT, BOSS_ROUNDS, 20, of(boss.domain).ifEmpty { of(Domain.LEGS) }.take(1)),
        )
        val circuit = Circuit(
            id = id, name = "${rank(tier)}-rank gate: ${boss.place}", tier = tier, mode = CircuitMode.HYBRID, blocks = blocks,
            baseXp = tier.baseXp, rating = tier.circuitRating,
            estimatedMinutes = com.esf.calisthenics.core.domain.training.SessionScoring.let { s -> blocks.sumOf { s.estimatedSeconds(it) } / 60 },
            custom = true,
        )
        return Gate(id, tier, rank(tier), boss.place, boss.title, circuit)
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
