package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.arena.Arena
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.growth.Friends
import com.esf.calisthenics.core.domain.growth.RealBoard
import com.esf.calisthenics.core.domain.growth.RealBoard.Board
import com.esf.calisthenics.core.domain.growth.RealBoard.Proof
import com.esf.calisthenics.core.domain.growth.Weekly
import com.esf.calisthenics.core.domain.story.Passports
import com.esf.calisthenics.core.model.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V56RealBoardTest {
    private val now = 1_798_000_000_000L
    private val week = Weekly.weekIndex(now / DAY_MS)
    private val me = Athlete("me", "Kai", rating = 1200)
    private fun friend(id: String, name: String, score: Int, week: Long = this.week, key: String = "k$id", sent: Long = now - 1000) =
        Friend(id, name, Tier.ADVANCED, 1500, week = week, weekScore = score, sentAtMillis = sent, key = key)
    private fun member(id: String, name: String, score: Int, key: String = "k$id", sent: Long = now - 500) =
        CrewMember(name, 1400, Tier.INTERMEDIATE, score, id, week, 2, sent, key)

    @Test fun `alone there is nobody but the athlete`() {
        assertEquals(0, RealBoard.others(me, GrowthState(), now))
        assertTrue(RealBoard.of(Board.WEEK, me, GrowthState(), now).isEmpty())
        assertTrue(RealBoard.of(Board.JUDGED, me, GrowthState(), now).isEmpty())
        assertEquals(listOf(true), RealBoard.of(Board.LEVEL, me, GrowthState(), now).map { it.me })
    }

    @Test fun `this week holds only results of this week, the same result shares a rank`() {
        val g = GrowthState(weekly = mapOf(week to 30), friends = listOf(friend("aaaa", "Omar", 40), friend("bbbb", "Lina", 30), friend("cccc", "Old", 99, week - 1), friend("dddd", "Zero", 0)))
        val b = RealBoard.of(Board.WEEK, me, g, now)
        assertEquals(listOf("Omar", me.name, "Lina"), b.map { it.name })
        assertEquals(listOf(1, 2, 2), b.map { it.rank })
        assertEquals(listOf(Proof.SIGNED, Proof.YOU, Proof.SIGNED), b.map { it.proof })
        assertEquals(4, RealBoard.others(me, g, now))
    }

    @Test fun `a friend in the club is one person with the newest news`() {
        val g = GrowthState(friends = listOf(friend("aaaa", "Omar", 40)), crew = Crew("C", "ABCDEF", listOf(member(Friends.idOf(me), me.name, 5), member("aaaa", "Omar", 45), member("", "Written", 60))))
        assertEquals(listOf(45), RealBoard.of(Board.WEEK, me, g, now).map { it.value })
        assertEquals(1, RealBoard.others(me, g, now))
    }

    @Test fun `a line from another phone than the friend's does not replace it`() {
        val g = GrowthState(friends = listOf(friend("aaaa", "Omar", 40)), crew = Crew("C", "ABCDEF", listOf(member("aaaa", "Omar", 9000, key = "thief"))))
        assertEquals(listOf(40), RealBoard.of(Board.WEEK, me, g, now).map { it.value })
        val unsigned = GrowthState(friends = listOf(friend("aaaa", "Omar", 40, key = "")))
        assertEquals(Proof.UNSIGNED, RealBoard.of(Board.WEEK, me, unsigned, now).single().proof)
    }

    private fun match(id: String, winner: String): Match {
        var m = Arena.create("Park $id", "Kai", "org", true, listOf("pullup"), 1, 60, now)
        m = Arena.join(m, me.name, Passports.number(me.id), "mine", me.tier, now)
        m = Arena.join(m, "Omar", "ESF-1", "komar", Tier.ADVANCED, now)
        m = Arena.join(m, "Lina", now = now)
        m.players.forEach { p ->
            m = Arena.count(m, p.id, "pullup", if (p.name == winner) 12 else 5, now, now + 30_000, "Camera")
            m = Arena.decide(m, m.done.last().id, SetVerdict.APPROVED, now = now)
        }
        return Arena.close(m, now)
    }

    @Test fun `judged counts finished matches, and nobody proves their own result`() {
        val g = GrowthState(matches = listOf(match("m1", "Omar"), match("m2", "Omar"), match("m3", "Lina").copy(closedAtMillis = null)))
        val b = RealBoard.of(Board.JUDGED, me, g, now)
        assertEquals("Omar", b.first().name)
        assertTrue(b.first().detail, b.first().detail.startsWith("2 won of 2"))
        assertTrue(b.none { it.me })
        assertEquals("a name alone is somebody else in each match", 2, b.count { it.name == "Lina" })
        assertTrue(b.all { it.proof == Proof.JUDGED })
    }

    @Test fun `a result from another judge counts, one from the own phone or an altered match does not`() {
        val r = MatchResult("x", "Cup", 50, 1, 3, "Sara", now, key = "s")
        assertTrue(RealBoard.of(Board.JUDGED, me, GrowthState(matchResults = listOf(r.copy(own = true), r.copy(matchId = "y", of = 1))), now).isEmpty())
        val b = RealBoard.of(Board.JUDGED, me, GrowthState(matchResults = listOf(r, r)), now).single()
        assertEquals("1 won of 1 · best 50 points", b.detail)
        val m = match("m1", "Omar")
        val changed = m.copy(log = m.log.map { it.copy(text = it.text + "!") })
        assertTrue(RealBoard.of(Board.JUDGED, me, GrowthState(matches = listOf(changed)), now).isEmpty())
    }
}
