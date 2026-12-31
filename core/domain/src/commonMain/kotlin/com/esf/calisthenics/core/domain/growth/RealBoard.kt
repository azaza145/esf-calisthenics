package com.esf.calisthenics.core.domain.growth

import com.esf.calisthenics.core.domain.arena.Arena
import com.esf.calisthenics.core.domain.story.Passports
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.Tier

/**
 * The real people the athlete knows: friends, their club, and whoever a judge saw in a match. No server: each line is as fresh as
 * the last message, and says where it comes from. Nothing here changes anybody's Elo.
 */
object RealBoard {
    /** How sure a line is. Only [JUDGED] was seen by somebody else. */
    enum class Proof(val words: String) {
        JUDGED("Judged in a match"),
        SIGNED("Signed by their phone, checked by nobody"),
        UNSIGNED("Not signed: anyone could have written it"),
        YOU("Your own phone"),
    }

    enum class Board(val title: String, val about: String) {
        WEEK("This week", "The same challenge for everybody, as each athlete's phone says it."),
        JUDGED("Judged", "Only finished matches with a judge and at least two athletes. More wins first, then the best points."),
        LEVEL("Elo", "The Elo on each athlete's own phone. It comes from training and from training partners made up by the app, so take it as a hint."),
    }

    /** [value] sorts the board and [detail] explains it. [sentAt] is null when it doesn't get old. */
    data class Line(val name: String, val tier: Tier?, val value: Int, val detail: String, val proof: Proof, val sentAt: Long?, val me: Boolean = false, val rank: Int = 0)

    private class Person(val name: String, val tier: Tier, val elo: Int, val week: Long, val score: Int, val sentAt: Long, val key: String, val me: Boolean)

    /** Friends and club members, once each, with their newest news. The athlete is first. */
    private fun people(a: Athlete, g: GrowthState, now: Long): List<Person> {
        val mine = Friends.me(a, g, now)
        val friends = g.friends.map { it.id to Person(it.name, it.tier, it.elo, it.week, it.weekScore, it.sentAtMillis, it.key, false) }
        // Somebody written down by name in an older version has no id: nobody ever sent that line.
        val club = g.crew?.members.orEmpty().filter { it.id.isNotEmpty() }.map { it.id to Person(it.name, it.tier, it.elo, it.week, it.weeklyScore, it.sentAtMillis, it.key, false) }
        val others = (friends + club).filter { it.first != mine.id }.groupBy({ it.first }, { it.second }).values.map { same ->
            // A friend's phone is known: a newer line of the club from another phone waits for a yes there, and doesn't count here.
            val known = same.first()
            same.filter { known.key.isEmpty() || it.key == known.key }.maxBy { it.sentAt }
        }
        return listOf(Person(mine.name, a.tier, a.rating, mine.week, mine.weekScore, now, "", true)) + others
    }

    /** How many real people there are, without the athlete. */
    fun others(a: Athlete, g: GrowthState, now: Long): Int = people(a, g, now).size - 1

    fun of(board: Board, a: Athlete, g: GrowthState, now: Long): List<Line> = when (board) {
        Board.WEEK -> {
            val c = Weekly.current(now)
            people(a, g, now).filter { it.week == c.week && it.score > 0 }.map { it.line(it.score, "${it.score} ${c.unit}") }
        }
        Board.LEVEL -> people(a, g, now).map { it.line(it.elo, "Elo ${it.elo}") }
        Board.JUDGED -> judged(a, g)
    }.let(::ranked)

    private fun Person.line(value: Int, detail: String) =
        Line(name, tier, value, detail, if (me) Proof.YOU else if (key.isEmpty()) Proof.UNSIGNED else Proof.SIGNED, sentAt.takeIf { !me }, me)

    /** The same result, the same rank. */
    private fun ranked(all: List<Line>): List<Line> {
        val sorted = all.sortedWith(compareByDescending<Line> { it.value }.thenByDescending { it.me }.thenBy { it.name })
        return sorted.map { l -> l.copy(rank = sorted.indexOfFirst { it.value == l.value } + 1) }
    }

    private class Seen(val name: String, val tier: Tier?, val won: Boolean, val points: Int)

    private fun judged(a: Athlete, g: GrowthState): List<Line> {
        val number = Passports.number(a.id)
        // Judged here: everybody but the athlete, whose own phone can't prove anything for them.
        val here = g.matches.filter { it.closedAtMillis != null && it.players.size > 1 && Arena.intact(it) }.flatMap { m ->
            Arena.ranking(m).filter { it.player.number != number }.map { p ->
                // The phone of a scanned passport says who it is. A name alone only counts inside its own match.
                (p.player.key ?: "${m.id}|${p.player.id}") to Seen(p.player.name, p.player.tier, p.rank == 1 && p.points > 0, p.points)
            }
        }
        val others = here.groupBy({ it.first }, { it.second }).values.map { line(it.first().name, it.first().tier, it, false) }
        val mine = g.matchResults.filter { it.proves }.distinctBy { it.matchId }.map { Seen(a.name, a.tier, it.rank == 1 && it.points > 0, it.points) }
        return others + listOfNotNull(mine.takeIf { it.isNotEmpty() }?.let { line(a.name, a.tier, it, true) })
    }

    private fun line(name: String, tier: Tier?, seen: List<Seen>, me: Boolean): Line {
        val won = seen.count { it.won }
        val best = seen.maxOf { it.points }.coerceIn(0, MOST - 1)
        return Line(name, tier, won * MOST + best, "$won won of ${seen.size} · best $best points", Proof.JUDGED, null, me)
    }

    private const val MOST = 100_000
}
