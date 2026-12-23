package com.esf.calisthenics.core.domain.training

import com.esf.calisthenics.core.model.BlockFormat
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.CircuitBlock
import com.esf.calisthenics.core.model.CircuitItem
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.Domain
import com.esf.calisthenics.core.model.Exercise
import kotlin.math.roundToInt

/** One block as the athlete designs it in the builder. */
data class BlockDraft(
    val name: String = "Block",
    val format: BlockFormat = BlockFormat.CIRCUIT,
    val rounds: Int = 3,
    val restSeconds: Int = 60,
    val items: List<Pair<Exercise, Int>> = emptyList(),
)

/**
 * Turns the athlete's own design into a playable [Circuit]. Custom circuits earn XP scaled to their
 * volume (capped so they never beat a rated session) and are never rated games.
 */
object CircuitBuilder {
    const val MAX_ROUNDS = 20
    const val MAX_ITEMS = 12
    const val MAX_XP = 120

    fun build(id: String, name: String, blocks: List<BlockDraft>): Circuit {
        val real = blocks.filter { it.items.isNotEmpty() }
        require(real.isNotEmpty()) { "Add at least one exercise" }
        val built = real.map { b ->
            CircuitBlock(
                b.name.ifBlank { b.format.displayName },
                b.format,
                b.rounds.coerceIn(1, MAX_ROUNDS),
                if (b.format == BlockFormat.EMOM || b.format == BlockFormat.AMRAP) 0 else b.restSeconds.coerceIn(0, 600),
                b.items.take(MAX_ITEMS).map { (ex, target) -> CircuitItem(ex, target.coerceAtLeast(1)) },
            )
        }
        val exercises = built.flatMap { b -> b.items.map { it.exercise } }
        val tier = exercises.maxOf { it.level }
        val conditioning = exercises.count { it.domain == Domain.ENDURANCE }
        val mode = when {
            conditioning == 0 -> CircuitMode.STRENGTH
            conditioning == exercises.size -> CircuitMode.ENDURANCE
            else -> CircuitMode.HYBRID
        }
        val seconds = built.sumOf { SessionScoring.estimatedSeconds(it) }
        val minutes = (seconds / 60.0).roundToInt().coerceAtLeast(1)
        return Circuit(
            id = id,
            name = name.ifBlank { "My circuit" },
            tier = tier,
            mode = mode,
            blocks = built,
            baseXp = (minutes * 4 + exercises.size * 3).coerceIn(15, MAX_XP),
            rating = tier.circuitRating,
            estimatedMinutes = minutes,
            custom = true,
        )
    }

    /** Back to an editable draft. */
    fun drafts(circuit: Circuit): List<BlockDraft> = circuit.blocks.map { b ->
        BlockDraft(b.name, b.format, b.rounds, b.restSeconds, b.items.map { it.exercise to it.target })
    }
}
