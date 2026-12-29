package com.esf.calisthenics.core.domain.growth

import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Crew
import com.esf.calisthenics.core.model.CrewMember
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.Tier

/**
 * A club without a server: its board travels as a message. Whoever opens it gets everybody's latest line, adds their own
 * and can send it on, so the board in the group chat keeps growing whoever sends it. Of two lines about the same athlete
 * the newer one wins, and an athlete's own line only ever comes from their own phone.
 *
 * Every line is signed by the phone it is about, for this club only. So a member can pass on the lines of others but not change
 * them, and a line from another phone than before waits for a yes (see [moved]).
 *
 * Nobody checks what the lines say. They never touch anyone's Elo, XP or ranks.
 */
object Clubs {
    const val HOST = "club"
    /** What fits in one message. */
    const val MAX_MEMBERS = 30
    /** Trainings a week the club aims for, for each member who is around. */
    const val GOAL_EACH = 3
    private const val AROUND_DAYS = 14
    /** Someone who sent nothing for so long is not passed on any more. */
    private const val KEEP_DAYS = 60
    private const val MAX_LINK = 6000
    /** Some chat apps cut a message after 4000 letters. The newest lines go first, and the others are on their way with somebody else. */
    private const val ROOM = 3400
    private const val MAX_VALUE = 100_000
    private const val MINUTE = 60_000L

    fun me(a: Athlete, g: GrowthState, now: Long): CrewMember {
        val f = Friends.me(a, g, now)
        val done = a.workouts.count { !it.suspicious && Weekly.weekIndex(it.atMillis / DAY_MS) == f.week }
        return CrewMember(f.name, f.elo, f.tier, f.weekScore, f.id, f.week, done, now / MINUTE * MINUTE)
    }

    fun create(name: String, a: Athlete, g: GrowthState, now: Long): Crew = Crews.create(Friends.clean(name, 24), me(a, g, now), now)

    /** The club with the athlete's own line as it is now, always first. */
    fun fresh(c: Crew, a: Athlete, g: GrowthState, now: Long): Crew {
        val mine = me(a, g, now)
        return c.copy(members = listOf(mine) + c.members.filterNot { it.id == mine.id || it.id.isEmpty() && it.name == mine.name })
    }

    enum class Outcome { JOINED, UPDATED, NOTHING_NEW, OTHER_CLUB, FULL }

    /** What opening [board] would do. Joining and changing clubs need a yes first; see [join]. */
    fun receive(g: GrowthState, board: Crew, a: Athlete, now: Long): Pair<GrowthState, Outcome> {
        val club = g.crew ?: return g to Outcome.OTHER_CLUB
        if (club.code != board.code) return g to Outcome.OTHER_CLUB
        val before = fresh(club, a, g, now)
        val after = merge(before, board, Friends.idOf(a))
        return g.copy(crew = after) to if (after == before) Outcome.NOTHING_NEW else Outcome.UPDATED
    }

    fun join(g: GrowthState, board: Crew, a: Athlete, now: Long): Pair<GrowthState, Outcome> {
        if (board.members.count { it.id != Friends.idOf(a) } >= MAX_MEMBERS) return g to Outcome.FULL
        return g.copy(crew = fresh(board, a, g, now)) to Outcome.JOINED
    }

    private fun merge(club: Crew, board: Crew, mine: String): Crew {
        val all = club.members.toMutableList()
        board.members.filter { it.id != mine && it.id !in club.removed }.forEach { m ->
            // Someone written down by name in an older version turns into the real one.
            val at = all.indexOfFirst { it.id == m.id }.takeIf { it >= 0 } ?: all.indexOfFirst { it.id.isEmpty() && it.name == m.name }
            if (at < 0) { if (all.size < MAX_MEMBERS) all += m } else if (m.sentAtMillis > all[at].sentAtMillis && (all[at].key.isEmpty() || m.key == all[at].key)) all[at] = m
        }
        return club.copy(members = all)
    }

    /** Newer lines on [board] that a different phone signed than the one the member had: a new phone, or somebody else. */
    fun moved(c: Crew, board: Crew, mine: String): List<CrewMember> = board.members.filter { m ->
        m.id != mine && m.key.isNotEmpty() && c.members.any { it.id == m.id && it.key.isNotEmpty() && it.key != m.key && m.sentAtMillis > it.sentAtMillis }
    }

    /** The athlete says that [m] really is on this new phone. */
    fun accept(c: Crew, m: CrewMember): Crew = c.copy(members = c.members.map { if (it.id == m.id) m else it })

    /** On this phone only: they leave the board, and the next message doesn't bring them back. */
    fun remove(c: Crew, m: CrewMember): Crew =
        c.copy(members = c.members - m, removed = if (m.id.isEmpty()) c.removed else (c.removed - m.id + m.id).takeLast(100))

    /** This week together. [ranking]: only who has a result in this week's challenge, best first. */
    data class Week(val trainings: Int, val goal: Int, val ranking: List<CrewMember>) {
        val reached: Boolean get() = goal > 0 && trainings >= goal
    }

    fun week(c: Crew, now: Long): Week {
        val week = Weekly.weekIndex(now / DAY_MS)
        val here = c.members.filter { it.week == week }
        val around = c.members.count { it.sentAtMillis >= now - AROUND_DAYS * DAY_MS }
        return Week(here.sumOf { it.trainings }, around * GOAL_EACH, here.filter { it.weeklyScore > 0 }.sortedByDescending { it.weeklyScore })
    }

    // --- the link -------------------------------------------------------------------------------

    private fun line(m: CrewMember) =
        listOf(m.id, ChallengeLink.enc(m.name).replace("~", "%7E"), m.tier.ordinal, m.elo, m.week, m.weeklyScore, m.trainings, (m.sentAtMillis / MINUTE).toString(36)).joinToString("!")

    /** What a member's phone signs. The club is part of it: a line can't be carried into another one. */
    private fun signed(code: String, line: String) = "esf-club|$code|$line"

    /** The athlete's own line, [mine], is signed here with [seal]. Of the others only lines go out that whoever reads them can check. */
    fun link(c: Crew, now: Long, seal: LinkSeal? = null, mine: String = ""): String {
        var room = ROOM
        val members = c.members.filter { it.id.isNotEmpty() && it.sentAtMillis >= now - KEEP_DAYS * DAY_MS && (it.id == mine || it.key.isEmpty() || it.seal.isNotEmpty()) }
            .sortedWith(compareByDescending<CrewMember> { it.id == mine }.thenByDescending { it.sentAtMillis }).take(MAX_MEMBERS).map { m ->
                val line = line(m)
                val own = if (m.id == mine && seal != null) seal.sign(signed(c.code, line)) else ""
                when {
                    own.isNotEmpty() -> "$line!${seal?.mine}!$own"
                    m.seal.isNotEmpty() -> "$line!${m.key}!${m.seal}"
                    else -> line
                }
            }.takeWhile { room -= it.length + 1; room >= 0 }.joinToString("~")
        return "${ChallengeLink.SCHEME}://$HOST?c=${c.code}&n=${ChallengeLink.enc(c.name)}&b=${(c.createdAtMillis / MINUTE).toString(36)}&m=$members"
    }

    /** The board in [text], which may be a whole message around a link. Null when there is none. A line that makes no sense, or that was changed, is left out. */
    fun parse(text: String, now: Long, seal: LinkSeal? = null): Crew? = runCatching {
        val start = text.indexOf("${ChallengeLink.SCHEME}://$HOST?")
        if (start < 0) return null
        val link = text.substring(start).takeWhile { !it.isWhitespace() }
        if (link.length > MAX_LINK) return null
        val q = link.substringAfter('?').split('&').associate { it.substringBefore('=') to it.substringAfter('=', "") }
        fun time(s: String): Long = s.toLong(36).also { require(it in 0..Int.MAX_VALUE.toLong()) } * MINUTE
        val code = q.getValue("c").takeIf { it.length == 6 && it.all { c -> c in 'A'..'Z' || c in '2'..'9' } } ?: return null
        val name = Friends.clean(ChallengeLink.dec(q.getValue("n")), 24).ifEmpty { return null }
        val members = q["m"].orEmpty().split('~').filter { it.isNotEmpty() }.take(MAX_MEMBERS).mapNotNull { one ->
            runCatching {
                val p = one.split('!')
                val signature = p.getOrNull(9).orEmpty()
                if (seal != null && p.size > 8) require(p.size == 10 && seal.verify(p[8], signed(code, p.take(8).joinToString("!")), signature))
                val sent = time(p[7])
                // A phone with a wrong clock may be a day ahead, no more: a line from next year would never be replaced.
                require(sent <= now + DAY_MS && Friends.isId(p[0]) && p[3].toInt() in 100..4000)
                CrewMember(
                    Friends.clean(ChallengeLink.dec(p[1]), 24).ifEmpty { "Athlete" }, p[3].toInt(), Tier.entries[p[2].toInt()], p[5].toInt().coerceIn(0, MAX_VALUE), p[0],
                    p[4].toLong(), p[6].toInt().coerceIn(0, 50), sent,
                    key = if (seal != null) p.getOrNull(8).orEmpty() else "", seal = if (seal != null) signature else "",
                )
            }.getOrNull()
        }.distinctBy { it.id }
        if (members.isEmpty()) null else Crew(name, code, members, time(q.getValue("b")))
    }.getOrNull()

    /** Whole message for the share sheet. */
    fun message(c: Crew, now: Long, seal: LinkSeal? = null, mine: String = ""): String {
        val w = week(c, now)
        val best = w.ranking.firstOrNull()?.let { " ${it.name} leads ${Weekly.current(now).title} with ${it.weeklyScore}." }.orEmpty()
        return "Club \"${c.name}\" on ESF Calisthenics: ${w.trainings} training${if (w.trainings == 1) "" else "s"} together this week.$best " +
            "To join or to see the board, copy this message and paste it in the app under Hub, Club: ${link(c, now, seal, mine)}"
    }
}
