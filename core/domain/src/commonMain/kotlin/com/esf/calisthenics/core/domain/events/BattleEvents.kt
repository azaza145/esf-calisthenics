package com.esf.calisthenics.core.domain.events

import com.esf.calisthenics.core.domain.assessment.AssessmentEngine
import com.esf.calisthenics.core.domain.elo.EloEngine
import com.esf.calisthenics.core.domain.rivals.RivalSimulator
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.EventKind
import com.esf.calisthenics.core.model.EventMatch
import com.esf.calisthenics.core.model.EventParticipant
import com.esf.calisthenics.core.model.EventRun
import com.esf.calisthenics.core.model.EventStatus
import com.esf.calisthenics.core.model.Rival
import com.esf.calisthenics.core.model.Tier
import kotlin.random.Random

data class EventWeek(val year: Int, val week: Int) {
    val label: String get() = "week $week"
}

/** One event of the week as the athlete sees it: open until entered. */
data class EventBoardEntry(val kind: EventKind, val week: EventWeek, val key: String, val run: EventRun?) {
    val status: EventStatus get() = run?.status ?: EventStatus.OPEN
}

/**
 * Weekly battle events.
 *
 *  - The week is the ISO week (UTC). Each week 3 of the 4 formats run, rotating with the week number,
 *    so the schedule is the same for everyone and changes every Monday.
 *  - One division per verified tier. Bracket: you + 7 simulated rivals of that tier, seeded by Elo,
 *    single elimination: quarter-finals 1v8, 4v5, 2v7, 3v6, then semis and the final.
 *  - Your matches: you do the test live; the rival's result comes from [RivalSimulator] (rating-based, ±15%).
 *    Higher score wins; a tie goes to the better seed. Every match of yours is a rated Elo game (normal K).
 *  - Matches between two rivals are resolved by Elo expected score: A wins with probability E(A, B).
 *  - Rewards: 100 XP per match won, champion +500 XP and a badge, runner-up +200 XP.
 */
object BattleEvents {
    const val BRACKET_SIZE = 8
    const val ROUNDS = 3
    const val XP_PER_WIN = 100
    const val XP_CHAMPION = 500
    const val XP_RUNNER_UP = 200
    const val YOU_ID = "you"
    private const val EVENTS_PER_WEEK = 3

    /** First-round pairings by seed, in bracket order so that slot 2k and 2k+1 meet next round. */
    val FIRST_ROUND_SEEDS = listOf(1 to 8, 4 to 5, 2 to 7, 3 to 6)

    fun weekOf(nowMillis: Long): EventWeek {
        // ISO-8601 week (UTC): the week belongs to the year of its Thursday.
        val day = nowMillis.floorDiv(86_400_000L)
        val dow = (day + 3).mod(7L) // 0 = Monday
        val thursday = day - dow + 3
        val year = com.esf.calisthenics.core.domain.growth.Season.civil(thursday).first
        val jan1 = com.esf.calisthenics.core.domain.growth.Season.epochDay(year, 1, 1)
        return EventWeek(year, ((thursday - jan1) / 7 + 1).toInt())
    }

    fun kindsFor(week: EventWeek): List<EventKind> {
        val all = EventKind.entries
        val offset = (week.year * 53 + week.week).mod(all.size)
        return List(EVENTS_PER_WEEK) { all[(offset + it) % all.size] }
    }

    fun key(kind: EventKind, week: EventWeek, tier: Tier) = "${week.year}-W${week.week}:${kind.name}:${tier.name}"

    fun roundName(round: Int): String = when (round) {
        0 -> "Quarter-final"
        1 -> "Semi-final"
        else -> "Final"
    }

    /** Score of one performance: raw result for single-test events, sum of 0..100 test scores otherwise. */
    fun score(kind: EventKind, raws: Map<AssessmentTest, Double>): Double =
        if (kind.tests.size == 1) raws.getValue(kind.tests.single())
        else kind.tests.sumOf { AssessmentEngine.scoreTest(it, raws.getValue(it)) }

    fun simulateScore(kind: EventKind, rating: Int, random: Random): Double {
        val rival = Rival("sim", "sim", "", rating, 100, RivalSimulator.tierForRating(rating))
        return score(kind, kind.tests.associateWith { RivalSimulator.simulateResult(rival, it, random) })
    }

    /** Seeds the 8 participants by rating (ties: you first) and builds the quarter-finals. */
    fun seed(you: EventParticipant, rivals: List<Rival>): List<EventMatch> {
        require(rivals.size == BRACKET_SIZE - 1) { "A bracket needs ${BRACKET_SIZE - 1} rivals" }
        val field = (listOf(you) + rivals.map { EventParticipant(it.id, it.name, it.rating, 0) })
            .sortedWith(compareByDescending<EventParticipant> { it.rating }.thenByDescending { it.isYou })
            .mapIndexed { i, p -> p.copy(seed = i + 1) }
        val bySeed = field.associateBy { it.seed }
        return FIRST_ROUND_SEEDS.mapIndexed { slot, (a, b) -> EventMatch(0, slot, bySeed.getValue(a), bySeed.getValue(b)) }
    }

    fun createRun(
        kind: EventKind,
        week: EventWeek,
        tier: Tier,
        name: String,
        rating: Int,
        nowMillis: Long,
    ): EventRun {
        val key = key(kind, week, tier)
        val rivals = RivalSimulator.eventRivals(tier, BRACKET_SIZE - 1, Random(key.hashCode()))
        return EventRun(
            key = key, kind = kind, week = week.week, year = week.year, tier = tier,
            matches = seed(EventParticipant(YOU_ID, name, rating, 0, isYou = true), rivals),
            status = EventStatus.IN_PROGRESS,
            ratingBefore = rating, ratingAfter = rating,
            startedAtMillis = nowMillis,
        )
    }

    fun currentRound(run: EventRun): Int = run.matches.filter { !it.played }.minOfOrNull { it.round } ?: (ROUNDS - 1)

    fun yourOpenMatch(run: EventRun): EventMatch? =
        if (run.status != EventStatus.IN_PROGRESS) null
        else run.matches.firstOrNull { !it.played && it.involves(YOU_ID) }

    private fun winnerOf(m: EventMatch) = if (m.winnerId == m.a.id) m.a else m.b

    private fun simulateMatch(m: EventMatch, random: Random): EventMatch {
        val aWins = random.nextDouble() < EloEngine.expectedScore(m.a.rating, m.b.rating)
        return m.copy(winnerId = if (aWins) m.a.id else m.b.id)
    }

    /** Builds the next round from the finished one; no-op once the final has been played. */
    private fun advance(matches: List<EventMatch>, round: Int): List<EventMatch> {
        val done = matches.filter { it.round == round }.sortedBy { it.slot }
        if (done.size < 2) return matches
        val next = done.chunked(2).mapIndexed { slot, (x, y) -> EventMatch(round + 1, slot, winnerOf(x), winnerOf(y)) }
        return matches + next
    }

    /** Plays out every remaining match between rivals (after you are knocked out). */
    private fun simulateRest(matches: List<EventMatch>, fromRound: Int, random: Random): List<EventMatch> {
        var all = matches
        for (r in fromRound until ROUNDS) {
            all = all.map { if (it.round == r && !it.played) simulateMatch(it, random) else it }
            if (r < ROUNDS - 1) all = advance(all, r)
        }
        return all
    }

    data class RoundResult(
        val run: EventRun,
        val match: EventMatch,
        val won: Boolean,
        val rivalRating: Int,
        /** XP from this match: win bonus plus champion / runner-up prize. */
        val xp: Int,
    )

    /**
     * Records your result for the current round, simulates the other matches of the round, and either
     * builds the next round or ends your run (finishing the bracket by simulation).
     * Ratings in the returned run are not updated here: [ratingAfter] is set by the caller.
     */
    fun playRound(run: EventRun, yourScore: Double, random: Random): RoundResult {
        val mine = requireNotNull(yourOpenMatch(run)) { "No match to play" }
        val rival = if (mine.a.isYou) mine.b else mine.a
        val rivalScore = simulateScore(run.kind, rival.rating, random)
        val youWin = when {
            yourScore > rivalScore -> true
            yourScore < rivalScore -> false
            else -> (if (mine.a.isYou) mine.a else mine.b).seed < rival.seed
        }
        val played = mine.copy(
            scoreA = if (mine.a.isYou) yourScore else rivalScore,
            scoreB = if (mine.a.isYou) rivalScore else yourScore,
            winnerId = if (youWin) YOU_ID else rival.id,
        )
        var matches = run.matches.map { if (it.round == played.round && it.slot == played.slot) played else it }
        matches = matches.map { if (it.round == played.round && !it.played) simulateMatch(it, random) else it }

        val isFinal = played.round == ROUNDS - 1
        val status: EventStatus
        var xp = if (youWin) XP_PER_WIN else 0
        when {
            youWin && isFinal -> { status = EventStatus.CHAMPION; xp += XP_CHAMPION }
            youWin -> { status = EventStatus.IN_PROGRESS; matches = advance(matches, played.round) }
            isFinal -> { status = EventStatus.RUNNER_UP; xp += XP_RUNNER_UP }
            else -> {
                status = EventStatus.ELIMINATED
                matches = simulateRest(advance(matches, played.round), played.round + 1, random)
            }
        }
        val updated = run.copy(matches = matches, status = status, xpEarned = run.xpEarned + xp)
        return RoundResult(updated, played, youWin, rival.rating, xp)
    }

    fun championBadge(run: EventRun): String = "Champion – ${run.kind.title} week ${run.week}"
}
