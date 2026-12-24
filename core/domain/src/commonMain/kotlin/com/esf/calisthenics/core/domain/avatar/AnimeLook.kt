package com.esf.calisthenics.core.domain.avatar

import com.esf.calisthenics.core.domain.OpenEdition
import com.esf.calisthenics.core.model.Archetype
import com.esf.calisthenics.core.model.Tier

enum class EyeShape { ROUND, SHARP, CALM, FIERCE }
enum class FaceMark { NONE, SCAR, CHEEK_STRIPES, BEAUTY_MARK, BANDAGE, STAR_TATTOO }
enum class AnimeHair { SPIKY, SWEPT, TOPKNOT, FLOWING, MOHAWK, SHORT }
enum class Accessory { NONE, HEADBAND, WRAPS, SCARF, GLOVES }

/**
 * The anime look of one athlete. Built from the seed and prefs so it never changes by itself,
 * mirror-symmetric by default (faces read as "designed"), with a few seeded asymmetric details
 * (a scar on one side, a beauty mark) that make every athlete one of a kind.
 */
data class AnimeLook(
    val archetype: Archetype,
    val eyes: EyeShape,
    /** Index into [AnimeEngine.IRIS]. */
    val iris: Int,
    /** -1 (soft, worried) .. 1 (angry, determined). */
    val browAngle: Float,
    val mark: FaceMark,
    /** Mark on the athlete's left (true) or right side. */
    val markLeft: Boolean,
    val hair: AnimeHair,
    /** Number of hair spikes / locks, 5..11. */
    val spikes: Int,
    val accessory: Accessory,
    /** 0 none, 1 faint, 2 strong, 3 blazing: grows with tier and verification. */
    val aura: Int,
    /** Speed lines around the athlete (Advanced and Legend). */
    val speedLines: Boolean,
    /** Archetype colours (ARGB): primary and secondary. */
    val primary: Long,
    val secondary: Long,
) {
    /** A short code for the trading card: archetype + traits, e.g. "SB-F3-SCR". */
    val code: String get() = "${archetype.name.split('_').joinToString("") { it.take(1) }}-${eyes.name.take(1)}$iris-${mark.name.take(3)}"
}

object AnimeEngine {
    /** Iris colours: amber, emerald, sky, violet, crimson, gold, silver, teal (ARGB). */
    val IRIS = longArrayOf(0xFFE8A33D, 0xFF2FBF71, 0xFF3DA5FF, 0xFF9B5CFF, 0xFFE0364F, 0xFFFFC94D, 0xFFB8C4D6, 0xFF1FC7B6)

    fun colours(a: Archetype): Pair<Long, Long> = when (a) {
        Archetype.STREET_BRAWLER -> 0xFFE0364F to 0xFF1B1B24
        Archetype.SKY_GYMNAST -> 0xFF2BE4FF to 0xFFF4F2FF
        Archetype.SHADOW_NINJA -> 0xFF8B5CFF to 0xFF12101F
        Archetype.IRON_MONK -> 0xFFFF9A2E to 0xFF5A3A22
        Archetype.STORM_RUNNER -> 0xFFFFE14D to 0xFF2A4BDB
    }

    private fun hairFor(a: Archetype, pick: Int): AnimeHair {
        val opts = when (a) {
            Archetype.STREET_BRAWLER -> listOf(AnimeHair.SPIKY, AnimeHair.MOHAWK, AnimeHair.SHORT)
            Archetype.SKY_GYMNAST -> listOf(AnimeHair.SWEPT, AnimeHair.FLOWING, AnimeHair.SHORT)
            Archetype.SHADOW_NINJA -> listOf(AnimeHair.SWEPT, AnimeHair.SPIKY, AnimeHair.TOPKNOT)
            Archetype.IRON_MONK -> listOf(AnimeHair.TOPKNOT, AnimeHair.SHORT, AnimeHair.MOHAWK)
            Archetype.STORM_RUNNER -> listOf(AnimeHair.SPIKY, AnimeHair.SWEPT, AnimeHair.FLOWING)
        }
        return opts[pick.mod(opts.size)]
    }

    private fun accessoryFor(a: Archetype): Accessory = when (a) {
        Archetype.STREET_BRAWLER -> Accessory.WRAPS
        Archetype.SKY_GYMNAST -> Accessory.NONE
        Archetype.SHADOW_NINJA -> Accessory.SCARF
        Archetype.IRON_MONK -> Accessory.HEADBAND
        Archetype.STORM_RUNNER -> Accessory.GLOVES
    }

    fun look(s: AvatarSpec): AnimeLook {
        val archetype = s.prefs.archetype ?: Archetype.from(s.prefs.style, s.prefs.goal)
        // Independent seeded draws (a tiny LCG so iOS and Android give the same look).
        var x = s.seed.toLong() and 0xffffffffL
        fun next(n: Int): Int { x = (x * 1103515245L + 12345L) and 0x7fffffffL; return ((x ushr 8) % n).toInt() }
        val eyes = EyeShape.entries[next(EyeShape.entries.size)]
        val iris = next(IRIS.size)
        val brow = (next(9) - 3) / 5f
        val mark = FaceMark.entries[next(FaceMark.entries.size)]
        val markLeft = next(2) == 0
        val hair = hairFor(archetype, s.prefs.hair + next(3))
        val spikes = 5 + next(7)
        val aura = when {
            OpenEdition.on -> 3
            !s.verified -> 0
            s.tier == Tier.LEGEND -> 3
            s.tier == Tier.ADVANCED -> 2
            else -> 1
        }
        val (p, q) = colours(archetype)
        return AnimeLook(
            archetype = archetype, eyes = eyes, iris = iris, browAngle = brow.coerceIn(-1f, 1f), mark = mark, markLeft = markLeft,
            hair = hair, spikes = spikes, accessory = accessoryFor(archetype), aura = aura,
            speedLines = OpenEdition.on || (s.verified && s.tier >= Tier.ADVANCED), primary = p, secondary = q,
        )
    }
}
