package com.esf.calisthenics.core.domain.story

import com.esf.calisthenics.core.domain.elo.EloTitle
import com.esf.calisthenics.core.domain.skills.SkillCatalog
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.DuelOutcome
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.Tier

/** One stamp in the passport: something the athlete really did. [atMillis] is null when the day wasn't kept. */
data class PassportStamp(val title: String, val detail: String, val atMillis: Long? = null)

data class Passport(
    val number: String,
    val name: String,
    val tier: Tier,
    val title: String,
    val elo: Int,
    val verified: Boolean,
    val issuedAtMillis: Long?,
    val stamps: List<PassportStamp>,
    /** The two lines of letters at the bottom. */
    val code: List<String>,
) {
    /** For a screen reader. */
    val spoken: String get() = "Athlete passport of $name. Number $number. ${tier.displayName}, $title, Elo $elo. ${if (verified) "Verified" else "Not verified yet"}. " +
        if (stamps.isEmpty()) "No stamps yet." else "Stamps: ${stamps.joinToString { it.title }}."
}

/**
 * The athlete's identity in the app. The number stays the same for life; the rest follows what they earn.
 * It is made to be shown to others, so age, height and weight are never on it.
 */
object Passports {
    /** How many stamps fit on the page. */
    const val PAGE = 6
    const val CODE_LENGTH = 30

    /** Without 0, 1, I and O, which are easily mixed up. */
    private const val LETTERS = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"

    /** The same athlete always gets the same number, and it doesn't give their internal id away. */
    fun number(id: String): String {
        var h = 0xcbf29ce484222325uL
        "passport:$id".encodeToByteArray().forEach { h = (h xor it.toUByte().toULong()) * 0x100000001b3uL }
        h = (h xor (h shr 32)) * 0x9E3779B97F4A7C15uL
        val s = (0 until 8).map { LETTERS[((h shr (64 - 5 * (it + 1))) and 31uL).toInt()] }.joinToString("")
        return "ESF-${s.take(4)}-${s.drop(4)}"
    }

    fun of(a: Athlete, g: GrowthState): Passport {
        val number = number(a.id)
        return Passport(
            number, a.name, a.tier, EloTitle.of(a.rating).displayName, a.rating, a.verified,
            (a.assessment ?: a.verification)?.takenAtMillis?.takeIf { it > 0 } ?: a.workouts.minOfOrNull { it.atMillis },
            stamps(a, g), code(a, number),
        )
    }

    /** The most special first. */
    fun stamps(a: Athlete, g: GrowthState): List<PassportStamp> = buildList {
        a.unlockedSkills.maxByOrNull { SkillCatalog.byId(it.skillId).rarity }?.let { add(PassportStamp(SkillCatalog.byId(it.skillId).name, "Skill mastered", it.atMillis)) }
        if (a.verified) add(PassportStamp(a.tier.displayName, "Level verified", a.verifiedAtMillis))
        g.matchResults.filter { it.proves }.takeIf { it.isNotEmpty() }?.let { all ->
            val won = all.count { it.rank == 1 }
            if (won > 0) add(PassportStamp("Match won", if (won == 1) "1 win, judged" else "$won wins, judged", all.filter { it.rank == 1 }.minOf { it.atMillis }))
            else add(PassportStamp("Match", if (all.size == 1) "1 judged" else "${all.size} judged", all.minOf { it.atMillis }))
        }
        g.story.gatesClaimed.size.takeIf { it > 0 }?.let { add(PassportStamp("Gate cleared", if (it == 1) "1 gate" else "$it gates")) }
        a.duels.filter { it.outcome == DuelOutcome.WIN }.takeIf { it.isNotEmpty() }?.let { won -> add(PassportStamp("Duel won", if (won.size == 1) "1 win" else "${won.size} wins", won.minOf { it.atMillis })) }
        if (a.streakDays >= 7) add(PassportStamp("${a.streakDays} days", "Training streak"))
        g.story.casesSolved.takeIf { it > 0 }?.let { add(PassportStamp("Case solved", if (it == 1) "1 case" else "$it cases")) }
        a.events.size.takeIf { it > 0 }?.let { add(PassportStamp("Event", if (it == 1) "1 entered" else "$it entered")) }
        a.workouts.size.takeIf { it > 0 }?.let { n -> add(PassportStamp("First session", if (n == 1) "1 workout" else "$n workouts", a.workouts.minOf { it.atMillis })) }
    }

    private fun code(a: Athlete, number: String): List<String> {
        val name = a.name.uppercase().map { if (it in 'A'..'Z') it else '<' }.joinToString("").trim('<').replace(Regex("<+"), "<").ifEmpty { "ATHLETE" }
        val second = number.replace("-", "") + "<" + a.tier.name.take(3) + a.rating.coerceIn(0, 9999).toString().padStart(4, '0')
        return listOf("A<ESF$name", second).map { it.take(CODE_LENGTH).padEnd(CODE_LENGTH, '<') }
    }
}
