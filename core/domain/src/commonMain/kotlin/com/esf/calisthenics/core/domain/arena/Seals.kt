package com.esf.calisthenics.core.domain.arena

import com.esf.calisthenics.core.domain.elo.EloTitle
import com.esf.calisthenics.core.domain.growth.ChallengeLink
import com.esf.calisthenics.core.domain.story.Passport
import com.esf.calisthenics.core.domain.story.Passports
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.Match
import com.esf.calisthenics.core.model.MatchResult
import com.esf.calisthenics.core.model.SetVerdict
import com.esf.calisthenics.core.model.Tier

/** The phone's own key. The private half never leaves it. Keys and signatures are text without spaces, '/' or '!'. */
interface SealKey {
    val public: String
    fun sign(text: String): String
    fun verify(public: String, text: String, signature: String): Boolean
}

/** What somebody's QR code said, when nothing in it was changed. */
sealed interface Scanned {
    data class PassportOf(val number: String, val name: String, val tier: Tier, val elo: Int, val verified: Boolean, val matches: Int, val wins: Int, val key: String, val atMillis: Long) : Scanned
    data class JudgeAccess(val match: Match) : Scanned
    data class ResultOf(val number: String, val name: String, val result: MatchResult) : Scanned
    /** Not one of ours, damaged, or changed. [why] in words. */
    data class Refused(val why: String) : Scanned
}

/**
 * The codes phones show each other: a passport, the key that lets somebody judge, a result. Without a server the proof is a signature:
 * it shows which phone wrote the code and that nobody changed it since. It can't show that the person holding the phone is honest,
 * and no page may say more than that.
 */
class Seals(private val key: SealKey) {
    private fun seal(kind: String, fields: List<String>): String {
        val text = "$HEAD/$kind/${fields.joinToString("!") { ChallengeLink.enc(it) }}/${key.public}"
        return "$text/${key.sign(text)}"
    }

    private class Opened(val kind: String, val fields: List<String>, val by: String)

    private fun open(code: String): Opened? = runCatching {
        val parts = code.split('/')
        if (parts.size != 5 || parts[0] != HEAD) return null
        if (!key.verify(parts[3], parts.take(4).joinToString("/"), parts[4])) return null
        Opened(parts[1], parts[2].split('!').map { ChallengeLink.dec(it) }, parts[3])
    }.getOrNull()

    fun passport(p: Passport, g: GrowthState, now: Long): String =
        seal("P", listOf(p.number, p.name.take(24), p.tier.name, "${p.elo}", if (p.verified) "1" else "0", "${g.matchResults.count { it.proves }}", "${g.matchResults.count { it.proves && it.rank == 1 }}", sec(now)))

    /** For the worldwide board: this phone and passport belong to [account]. Good for a few minutes and for that account only. */
    fun account(account: String, passport: String, now: Long): String = seal("A", listOf(account, passport, sec(now)))

    /** Lets the owner of [judgeKey] judge [m] on their own phone, with the rules as they are now. */
    fun access(m: Match, judgeKey: String, now: Long): String =
        seal("J", listOf(m.id, m.name, m.organizer, if (m.sameMoves) "1" else "0", m.moves.joinToString("."), "${m.sets}", "${m.restSeconds}", judgeKey, sec(now)))

    /** The result of one athlete, for their own phone. Only for a closed match and an athlete with a passport. */
    fun result(m: Match, player: String): String? {
        val place = Arena.ranking(m).firstOrNull { it.player.id == player } ?: return null
        val number = place.player.number ?: return null
        val closed = m.closedAtMillis ?: return null
        val sets = Arena.of(m, player).filter { it.verdict == SetVerdict.APPROVED }.joinToString(";") { "${it.exercise}:${it.amount}:${Arena.points(m, it)}" + if (it.loadKg > 0) ":${it.loadKg}" else "" }
        return seal("R", listOf(number, place.player.name, m.id, m.name, "${place.points}", "${place.rank}", "${m.players.size}", m.judge, sec(closed), m.log.last().hash.take(16), sets, m.access.orEmpty(), m.organizerKey))
    }

    /** Reads a code, also out of a whole message. [now]: codes from the future are refused. */
    fun read(text: String, now: Long): Scanned {
        val code = Regex("$HEAD/[^\\s]+").find(text)?.value ?: return Scanned.Refused("This is not a code from the ESF app.")
        val o = open(code) ?: return Scanned.Refused("This code was changed or is damaged. Ask for it again.")
        return runCatching {
            val f = o.fields
            when (o.kind) {
                "P" -> Scanned.PassportOf(f[0].also { require(NUMBER.matches(it)) }, name(f[1]), Tier.valueOf(f[2]), f[3].toInt(), f[4] == "1", f[5].toInt(), f[6].toInt(), o.by, time(f[7], now))
                "J" -> access(o, code, now)
                "R" -> result(o, code, now)
                else -> Scanned.Refused("This code needs a newer version of the app.")
            }
        }.getOrElse { Scanned.Refused("This code is damaged. Ask for it again.") }
    }

    private fun access(o: Opened, code: String, now: Long): Scanned {
        val f = o.fields
        if (f[7] != key.public) return Scanned.Refused("This judge key was made for another phone.")
        if (now - time(f[8], now) > ACCESS_MS) return Scanned.Refused("This judge key is older than 7 days. Ask for a new one.")
        val moves = f[4].split('.').filter { it.isNotEmpty() }
        require(moves.all { ExerciseCatalog.find(it) != null } && moves.size <= Arena.MAX_SETS)
        return Scanned.JudgeAccess(Match(f[0], name(f[1], Arena.MAX_NAME), name(f[2]), o.by, time(f[8], now), f[3] == "1", moves, f[5].toInt().coerceIn(1, Arena.MAX_SETS), f[6].toInt().coerceIn(Arena.RESTS.first(), Arena.RESTS.last()), access = code))
    }

    private fun result(o: Opened, code: String, now: Long): Scanned {
        val f = o.fields
        // The judge is the organizer, or holds a key from the organizer for this match.
        val access = f[11].takeIf { it.isNotEmpty() }?.let { open(it) }
        val allowed = if (f[11].isEmpty()) f[12] == o.by else access != null && access.kind == "J" && access.by == f[12] && access.fields[0] == f[2] && access.fields[7] == o.by
        if (!allowed) return Scanned.Refused("The judge of this result had no key for the match.")
        val sets = f[10].split(';').filter { it.isNotEmpty() }
        return Scanned.ResultOf(f[0], name(f[1]), MatchResult(f[2], name(f[3], Arena.MAX_NAME), f[4].toInt(), f[5].toInt(), f[6].toInt(), name(f[7]), time(f[8], now), sets, o.by, code))
    }

    private fun sec(millis: Long) = (millis / 1000).toString(36)
    private fun time(s: String, now: Long) = (s.toLong(36) * 1000).also { require(it in 1..now + SLACK_MS) }
    private fun name(s: String, max: Int = 24) = s.filter { it >= ' ' }.trim().take(max)

    companion object {
        const val HEAD = "ESF1"
        private const val ACCESS_MS = 7 * 86_400_000L
        /** Two phones' clocks are never quite the same. */
        private const val SLACK_MS = 3_600_000L
        private val NUMBER = Regex("ESF-[2-9A-HJ-NP-Z]{4}-[2-9A-HJ-NP-Z]{4}")

        /** The owner's number changed phones, or somebody else uses it: the key seen first is the one that counts. */
        fun knownAs(g: GrowthState, p: Scanned.PassportOf): Boolean = g.knownKeys[p.number]?.let { it == p.key } ?: true
        fun remember(g: GrowthState, p: Scanned.PassportOf): GrowthState = if (p.number in g.knownKeys) g else g.copy(knownKeys = (g.knownKeys + (p.number to p.key)).entries.toList().takeLast(500).associate { it.toPair() })

        /** A result goes into the passport of the athlete it was written for, once. Judged on their own phone, it is kept but proves nothing. */
        fun keep(g: GrowthState, me: Athlete, r: Scanned.ResultOf, myKey: String): GrowthState? =
            if (r.number != Passports.number(me.id)) null else g.copy(matchResults = (listOf(r.result.copy(own = r.result.key == myKey)) + g.matchResults.filter { it.matchId != r.result.matchId || it.key != r.result.key }).take(200))

        /** Begins judging with a key. A match already here keeps what was done. */
        fun accept(g: GrowthState, a: Scanned.JudgeAccess, me: Athlete): GrowthState =
            if (g.matches.any { it.id == a.match.id }) g else Arena.save(g, a.match.copy(judge = me.name.trim().take(24)))

        fun title(elo: Int): String = EloTitle.of(elo).displayName
    }
}
