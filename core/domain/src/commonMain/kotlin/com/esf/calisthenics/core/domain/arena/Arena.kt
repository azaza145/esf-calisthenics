package com.esf.calisthenics.core.domain.arena

import com.esf.calisthenics.core.domain.growth.Hash
import com.esf.calisthenics.core.domain.training.ExerciseCatalog
import com.esf.calisthenics.core.domain.training.Mobility
import com.esf.calisthenics.core.domain.training.GearFit
import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.Match
import com.esf.calisthenics.core.model.MatchLine
import com.esf.calisthenics.core.model.MatchPlayer
import com.esf.calisthenics.core.model.MatchSet
import com.esf.calisthenics.core.model.MeasureUnit
import com.esf.calisthenics.core.model.SetVerdict
import com.esf.calisthenics.core.model.Tier
import kotlin.math.roundToInt

/** One line of how a set got its points, to be read by anybody. */
data class PointLine(val label: String, val points: Int)

data class SetPoints(val lines: List<PointLine>) {
    val total: Int get() = lines.sumOf { it.points }.coerceAtLeast(0)
}

/**
 * The points of a match. The same open rules for everyone, whoever judges and whatever anybody paid:
 *  - difficulty: what one rep (or 3 seconds of a hold) of this exercise is worth, times how many;
 *  - what the judge saw: technique and range, in fixed steps;
 *  - chaining: another exercise within [CHAIN_SECONDS] gives 10 % more, up to 50 %;
 *  - rest: longer than the match allows costs 1 % for every 3 s, down to half;
 *  - the judge can add or take off up to as many points as the set is worth, with a reason that stays in the log.
 */
object ArenaPoints {
    const val CHAIN_SECONDS = 10
    private const val CHAIN_STEP = 10
    private const val CHAIN_MOST = 50
    private const val HOLD_SECONDS = 3.0
    /** Added weight of this much is worth the exercise once more. */
    private const val LOAD_KG = 60.0
    val TECHNIQUE = listOf(100 to "Clean", 90 to "Small faults", 70 to "Big faults")
    val RANGE = listOf(100 to "Full range", 80 to "Short range")

    /** What one rep is worth, or 3 seconds. */
    fun worth(x: Exercise): Double {
        val level = when (x.level) { Tier.BEGINNER -> 1.0; Tier.INTERMEDIATE -> 2.0; Tier.ADVANCED -> 4.0; Tier.LEGEND -> 7.0 }
        return level * (if (x.skill) 1.5 else 1.0) * (1 + x.loadKg / LOAD_KG)
    }

    fun worthText(x: Exercise): String {
        val tenths = (worth(x) * 10).roundToInt()
        val n = if (tenths % 10 == 0) "${tenths / 10}" else "${tenths / 10}.${tenths % 10}"
        return "$n point${if (tenths == 10) "" else "s"} ${if (x.unit == MeasureUnit.SECONDS) "for 3 seconds" else "a rep"}"
    }

    /** The points of [set]. [before]: the sets this athlete did earlier in the same match, in order. */
    fun of(m: Match, set: MatchSet, before: List<MatchSet>): SetPoints {
        val x = ExerciseCatalog.find(set.exercise)?.copy(loadKg = set.loadKg) ?: return SetPoints(emptyList())
        val full = worth(x) * (if (x.unit == MeasureUnit.SECONDS) set.amount / HOLD_SECONDS else set.amount.toDouble())
        val lines = mutableListOf(PointLine("${set.amount} ${x.unit.short} · ${worthText(x)}", full.roundToInt()))
        var now = full
        fun take(label: String, percent: Int) {
            if (percent == 100) return
            val then = now * percent / 100
            lines += PointLine(label, then.roundToInt() - now.roundToInt())
            now = then
        }
        take(TECHNIQUE.firstOrNull { it.first == set.technique }?.second ?: "Technique", set.technique)
        take(RANGE.firstOrNull { it.first == set.range }?.second ?: "Range", set.range)
        val last = before.lastOrNull()
        if (last != null) {
            val links = chain(before + set)
            if (links > 0) take("Chained with ${if (links == 1) "the set" else "the $links sets"} before", 100 + (links * CHAIN_STEP).coerceAtMost(CHAIN_MOST))
            val over = rest(last, set) - m.restSeconds
            if (over > 0) take("Rested $over s too long", (100 - (over + 2) / 3).coerceAtLeast(50))
        }
        if (set.adjust != 0) lines += PointLine("Judge: ${set.reason}", set.adjust)
        return SetPoints(lines)
    }

    fun rest(a: MatchSet, b: MatchSet): Int = ((b.startedAtMillis - a.endedAtMillis) / 1000).toInt().coerceAtLeast(0)

    /** How many sets before the last one follow each other without a real rest, each with another exercise. */
    private fun chain(sets: List<MatchSet>): Int {
        var links = 0
        for (i in sets.lastIndex downTo 1) {
            val a = sets[i - 1]
            // A set that gave nothing carries nothing.
            if (a.amount > 0 && a.verdict != SetVerdict.REJECTED && rest(a, sets[i]) <= CHAIN_SECONDS && a.exercise != sets[i].exercise) links++ else break
        }
        return links
    }

    /** The most a judge may add or take off: what the set is worth without them. */
    fun mostAdjust(m: Match, set: MatchSet, before: List<MatchSet>): Int = of(m, set.copy(adjust = 0), before).total
}

/** The state of a match and everything that may change it. A closed match can't change any more. */
object Arena {
    const val MAX_NAME = 40
    const val MAX_PLAYERS = 64
    const val MAX_SETS = 10
    val RESTS = listOf(30, 60, 90, 120, 180)
    const val MAX_LOAD = 200.0
    const val MAX_REASON = 120
    /** Short enough for "no lockout", too long for "x". */
    const val LEAST_REASON = 4
    private const val MAX_MATCHES = 30

    private fun clean(s: String, max: Int) = s.filter { it >= ' ' }.trim().replace(Regex("\\s+"), " ").take(max)

    fun create(name: String, organizer: String, key: String, same: Boolean, moves: List<String>, sets: Int, rest: Int, now: Long): Match {
        val n = clean(name, MAX_NAME)
        val m = Match(
            id = Sha256.hex("$n|$key|$now").take(10), name = n, organizer = clean(organizer, 24), organizerKey = key, createdAtMillis = now, sameMoves = same,
            moves = if (same) moves.filter { ExerciseCatalog.find(it) != null }.take(MAX_SETS) else emptyList(), sets = sets.coerceIn(1, MAX_SETS), restSeconds = rest.coerceIn(RESTS.first(), RESTS.last()), judge = clean(organizer, 24),
        )
        return m.note(now, m.judge, "Match created: ${rules(m)}")
    }

    fun rules(m: Match): String = (if (m.sameMoves) "everyone does " + m.moves.joinToString(", ") { ExerciseCatalog.find(it)?.name ?: it } else "each athlete chooses ${m.sets} sets") + ", rest up to ${m.restSeconds} s"

    fun setsEach(m: Match): Int = if (m.sameMoves) m.moves.size else m.sets
    fun of(m: Match, player: String): List<MatchSet> = m.done.filter { it.player == player }
    /** Everyone's sets are done. */
    fun finished(m: Match): Boolean = m.players.isNotEmpty() && m.players.all { of(m, it.id).size >= setsEach(m) }

    /** Adds an athlete by name, or with what their passport says. The same passport can't come twice. */
    fun join(m: Match, name: String, number: String? = null, key: String? = null, tier: Tier? = null, now: Long): Match {
        val n = clean(name, 24)
        if (m.closedAtMillis != null || n.isEmpty() || m.players.size >= MAX_PLAYERS) return m
        val id = number ?: ("g" + Hash.fnv("match|${m.id}|${n.lowercase()}").toUInt().toString(36))
        if (m.players.any { it.id == id }) return m
        return m.copy(players = m.players + MatchPlayer(id, n, number, key, tier)).note(now, m.judge, "$n joined" + if (number != null) " with passport $number" else " by name")
    }

    /** Only somebody who has not started: what was done stays. */
    fun leave(m: Match, player: String, now: Long): Match {
        val p = m.players.firstOrNull { it.id == player } ?: return m
        return if (m.closedAtMillis != null || of(m, player).isNotEmpty()) m else m.copy(players = m.players - p).note(now, m.judge, "${p.name} left before starting")
    }

    /** The exercise of an athlete's next set, or null when they choose it, or have none left. */
    fun nextMove(m: Match, player: String): String? = if (m.sameMoves) m.moves.getOrNull(of(m, player).size) else null

    /** A counted set, waiting for the judge. */
    fun count(m: Match, player: String, exercise: String, amount: Int, startedAt: Long, endedAt: Long, counted: String, loadKg: Double = 0.0): Match {
        if (m.closedAtMillis != null || m.players.none { it.id == player } || of(m, player).size >= setsEach(m) || ExerciseCatalog.find(exercise) == null || Mobility.has(exercise)) return m
        val set = MatchSet((m.done.maxOfOrNull { it.id } ?: 0) + 1, player, exercise, amount.coerceIn(0, 10_000), startedAt, maxOf(startedAt, endedAt), if (ExerciseCatalog.find(exercise)!!.weighted) loadKg.coerceIn(0.0, MAX_LOAD) else 0.0, counted)
        return m.copy(done = m.done + set).note(endedAt, m.judge, "${who(m, player)}: ${set.amount} ${ExerciseCatalog.find(exercise)!!.let { "${it.unit.short} of ${it.name}" }}${if (set.loadKg > 0) " with ${GearFit.kg(set.loadKg)}" else ""}, counted by ${counted.lowercase()}")
    }

    /** Why a decision can't be taken, in words, or null when it can. */
    fun problem(m: Match, set: MatchSet, verdict: SetVerdict, technique: Int, range: Int, adjust: Int, reason: String): String? {
        val before = of(m, set.player).takeWhile { it.id != set.id }
        val most = ArenaPoints.mostAdjust(m, set.copy(technique = technique, range = range), before)
        val given = given(reason)
        return when {
            m.closedAtMillis != null -> "The match is closed."
            verdict == SetVerdict.WAITING -> "Approve or reject."
            ArenaPoints.TECHNIQUE.none { it.first == technique } || ArenaPoints.RANGE.none { it.first == range } -> "Unknown mark."
            verdict == SetVerdict.REJECTED && !given -> "Say why it is rejected."
            adjust != 0 && !given -> "Say why the points change."
            set.verdict != SetVerdict.WAITING && !given -> "Say why the decision changes."
            verdict == SetVerdict.APPROVED && adjust !in -most..most -> "At most $most points more or less."
            else -> null
        }
    }

    /** The judge's decision, or a later change of it. Refused without a reason where one is needed ([problem]). */
    fun decide(m: Match, setId: Int, verdict: SetVerdict, technique: Int = 100, range: Int = 100, adjust: Int = 0, reason: String = "", now: Long): Match {
        val old = m.done.firstOrNull { it.id == setId } ?: return m
        if (problem(m, old, verdict, technique, range, adjust, reason) != null) return m
        val why = clean(reason, MAX_REASON)
        val new = old.copy(verdict = verdict, technique = technique, range = range, adjust = if (verdict == SetVerdict.APPROVED) adjust else 0, reason = why)
        val was = if (old.verdict == SetVerdict.WAITING) "" else " (was ${points(m, old)})"
        val out = m.copy(done = m.done.map { if (it.id == setId) new else it })
        val said = if (verdict == SetVerdict.REJECTED) "rejected, 0 points" else "approved, ${points(out, new)} points" +
            (if (technique < 100) ", technique $technique%" else "") + (if (range < 100) ", range $range%" else "") + (if (adjust != 0) ", judge ${if (adjust > 0) "+" else ""}$adjust" else "")
        return out.note(now, m.judge, "${who(m, old.player)}, set ${place(m, old)}: $said$was" + if (why.isEmpty()) "" else ". Reason: $why")
    }

    private fun given(reason: String) = clean(reason, MAX_REASON).count { it.isLetterOrDigit() } >= LEAST_REASON

    /** The phone counted wrong: the judge's own count, with the reason. The set waits for a decision again. */
    fun recount(m: Match, setId: Int, amount: Int, reason: String, now: Long): Match {
        val old = m.done.firstOrNull { it.id == setId } ?: return m
        if (m.closedAtMillis != null || !given(reason) || amount !in 0..10_000 || amount == old.amount) return m
        val new = old.copy(amount = amount, counted = "Judge", verdict = SetVerdict.WAITING, adjust = 0, reason = "")
        return m.copy(done = m.done.map { if (it.id == setId) new else it }).note(now, m.judge, "${who(m, old.player)}, set ${place(m, old)}: count changed from ${old.amount} to $amount. Reason: ${clean(reason, MAX_REASON)}")
    }

    /** The athlete's last set is done again: the phone fell, somebody walked past. The log keeps what it was. */
    fun again(m: Match, setId: Int, reason: String, now: Long): Match {
        val old = m.done.firstOrNull { it.id == setId } ?: return m
        if (m.closedAtMillis != null || !given(reason) || of(m, old.player).last().id != setId) return m
        return m.copy(done = m.done - old).note(now, m.judge, "${who(m, old.player)}, set ${place(m, old)}: to be done again, was ${old.amount} (${points(m, old)} points). Reason: ${clean(reason, MAX_REASON)}")
    }

    private fun place(m: Match, set: MatchSet) = of(m, set.player).indexOfFirst { it.id == set.id } + 1

    /** 0 until the judge has approved it. */
    fun points(m: Match, set: MatchSet): Int = if (set.verdict != SetVerdict.APPROVED) 0 else breakdown(m, set).total
    fun breakdown(m: Match, set: MatchSet): SetPoints = ArenaPoints.of(m, set, of(m, set.player).takeWhile { it.id != set.id })
    fun total(m: Match, player: String): Int = of(m, player).sumOf { points(m, it) }

    data class Place(val rank: Int, val player: MatchPlayer, val points: Int)

    /** Best first. The same points: the same rank. */
    fun ranking(m: Match): List<Place> {
        val all = m.players.map { it to total(m, it.id) }.sortedByDescending { it.second }
        return all.map { (p, n) -> Place(all.count { it.second > n } + 1, p, n) }
    }

    /** What is in the way of closing, or null. */
    fun open(m: Match): String? = when {
        m.closedAtMillis != null -> "The match is closed."
        m.done.isEmpty() -> "Nobody has done a set yet."
        m.done.any { it.verdict == SetVerdict.WAITING } -> "Decide every set first."
        else -> null
    }

    fun close(m: Match, now: Long): Match = if (open(m) != null) m else m.copy(closedAtMillis = now)
        .note(now, m.judge, "Match closed. " + ranking(m).take(3).joinToString(", ") { "${it.rank}. ${it.player.name} ${it.points}" })

    // --- the log --------------------------------------------------------------------------------

    private fun who(m: Match, player: String) = m.players.firstOrNull { it.id == player }?.name ?: player
    private fun hash(m: Match, before: String, at: Long, by: String, text: String) = Sha256.hex("${m.id}|$before|$at|$by|$text").take(32)
    private fun Match.note(now: Long, by: String, text: String) = copy(log = log + MatchLine(now, by, text, hash(this, log.lastOrNull()?.hash.orEmpty(), now, by, text)))

    /** No line was changed, added in between or taken out since it was written. The end of the log is in every signed result. */
    fun intact(m: Match): Boolean {
        var before = ""
        return m.log.all { l -> (l.hash == hash(m, before, l.atMillis, l.by, l.text)).also { before = l.hash } }
    }

    fun save(g: GrowthState, m: Match): GrowthState = g.copy(matches = (listOf(m) + g.matches.filter { it.id != m.id }).take(MAX_MATCHES))
    fun remove(g: GrowthState, id: String): GrowthState = g.copy(matches = g.matches.filter { it.id != id })

    /** The whole match in words, to be sent or printed. [at]: writes a moment the way the phone does. */
    fun report(m: Match, at: (Long) -> String): String = buildString {
        appendLine("${m.name} · ESF match report")
        appendLine("Organizer: ${m.organizer} · Judge: ${m.judge} · ${at(m.createdAtMillis)}")
        appendLine("Rules: ${rules(m)}. Points = difficulty × amount, then technique, range, chaining, rest and the judge.")
        appendLine(if (m.closedAtMillis == null) "Not closed yet" else "Closed ${at(m.closedAtMillis!!)}")
        appendLine()
        ranking(m).forEach { p ->
            appendLine("${p.rank}. ${p.player.name}: ${p.points} points" + p.player.number?.let { " · passport $it" }.orEmpty())
            of(m, p.player.id).forEach { s ->
                appendLine("   ${ExerciseCatalog.find(s.exercise)?.name}: " + if (s.verdict == SetVerdict.REJECTED) "rejected (${s.reason})" else breakdown(m, s).lines.joinToString(", ") { "${it.label} ${if (it.points > 0) "+" else ""}${it.points}" })
            }
        }
        appendLine()
        appendLine("Decisions, oldest first:")
        m.log.forEach { appendLine("${at(it.atMillis)} ${it.by}: ${it.text}") }
        append("Log ${if (intact(m)) "intact" else "CHANGED AFTERWARDS"}, seal ${m.log.lastOrNull()?.hash?.take(16)}")
    }
}
