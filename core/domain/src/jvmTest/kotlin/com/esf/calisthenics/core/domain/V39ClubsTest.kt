package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.growth.Clubs
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.growth.Weekly
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Crew
import com.esf.calisthenics.core.model.CrewMember
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.Tier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V39ClubsTest {
    private val now = 1_798_500_000_000L / 60_000 * 60_000
    private val week = Weekly.weekIndex(now / DAY_MS)
    private val anna = Athlete("anna", "Anna")
    private val youssef = Athlete("youssef", "Youssef")
    private val sara = Athlete("sara", "Sara")
    private fun g(score: Int = 0) = GrowthState(weekly = if (score > 0) mapOf(week to score) else emptyMap())
    private fun send(c: Crew, at: Long = now) = Clubs.parse("Hi! " + Clubs.message(c, at) + "\nbye", at)!!

    @Test fun theBoardGrowsWhoeverSendsIt() {
        val annas = g(30).let { it.copy(crew = Clubs.create("Bar Wolves", anna, it, now)) }
        val (y, joined) = Clubs.join(g(42), send(annas.crew!!), youssef, now + 60_000)
        assertEquals(Clubs.Outcome.JOINED, joined)
        // Sara joins from Youssef's message and sends it on; Anna, who never wrote to Sara, gets both.
        val s = Clubs.join(g(35), send(y.crew!!, now + 120_000), sara, now + 120_000).first
        val (a, updated) = Clubs.receive(annas, send(s.crew!!, now + 180_000), anna, now + 180_000)
        assertEquals(Clubs.Outcome.UPDATED, updated)
        assertEquals(listOf("Youssef", "Sara", "Anna"), Clubs.week(a.crew!!, now).ranking.map { it.name })
        assertEquals(Clubs.Outcome.NOTHING_NEW, Clubs.receive(a, send(s.crew!!, now + 180_000), anna, now + 180_000).second)
    }

    @Test fun theNewerLineWinsAndMyOwnIsOnlyMine() {
        val club = Clubs.join(g(42), Clubs.create("Bar Wolves", anna, g(30), now), youssef, now).first.crew!!
        val late = club.copy(members = club.members.map { it.copy(weeklyScore = 999, sentAtMillis = now + 60_000) })
        val old = club.copy(members = club.members.map { it.copy(weeklyScore = 1, sentAtMillis = now - DAY_MS) })
        val mine = g(42).copy(crew = club)
        val after = Clubs.receive(mine, late, youssef, now).first
        assertEquals(mapOf("Youssef" to 42, "Anna" to 999), after.crew!!.members.associate { it.name to it.weeklyScore })
        assertEquals(after, Clubs.receive(after, old, youssef, now).first)
    }

    @Test fun anotherClubNeverReplacesMine() {
        val mine = g().let { it.copy(crew = Clubs.create("Bar Wolves", anna, it, now)) }
        val (same, outcome) = Clubs.receive(mine, Clubs.create("Others", sara, g(), now), anna, now)
        assertEquals(Clubs.Outcome.OTHER_CLUB, outcome)
        assertEquals(mine, same)
    }

    @Test fun whoIsRemovedStaysOut() {
        val club = Clubs.join(g(), Clubs.create("Bar Wolves", anna, g(), now), youssef, now).first.crew!!
        val without = Clubs.remove(club, club.members.first { it.name == "Anna" })
        val again = Clubs.receive(g().copy(crew = without), club, youssef, now).first
        assertEquals(listOf("Youssef"), again.crew!!.members.map { it.name })
    }

    @Test fun lastWeekDoesNotCount() {
        val old = CrewMember("Late", 1000, Tier.BEGINNER, 900, "lateid", week - 1, 9, now - 20 * DAY_MS)
        val club = Clubs.create("Bar Wolves", anna, g(10), now).let { it.copy(members = it.members + old) }
        val w = Clubs.week(club, now)
        assertEquals(listOf("Anna"), w.ranking.map { it.name })
        // Away for three weeks: the goal doesn't wait for them.
        assertEquals(0 to Clubs.GOAL_EACH, w.trainings to w.goal)
    }

    @Test fun aCrewOfAnOlderVersionBecomesAClub() {
        val old = Crew("Bar Wolves", "ABC234", listOf(CrewMember("Anna", 1000, Tier.BEGINNER, 40), CrewMember("Youssef", 1000, Tier.BEGINNER)), 5)
        val club = Clubs.fresh(old, anna, g(12), now)
        assertEquals(listOf("Anna", "Youssef"), club.members.map { it.name })
        assertEquals(12, club.members.first().weeklyScore)
        val board = Clubs.fresh(old.copy(members = emptyList()), youssef, g(42), now)
        assertEquals(listOf("Anna", "Youssef"), Clubs.receive(g().copy(crew = club), board, anna, now).first.crew!!.members.map { it.name })
    }

    @Test fun nonsenseIsRefused() {
        val club = Clubs.create("Bar Wolves", anna, g(), now)
        val link = Clubs.link(club, now)
        assertNull(Clubs.parse("hello", now))
        assertNull(Clubs.parse("esf://club?", now))
        assertNull(Clubs.parse(link.replace(club.code, "abc"), now))
        assertNull(Clubs.parse(link + "x".repeat(7000), now))
        assertEquals(1, Clubs.parse("$link~bad!line~x!!!!!!!", now)!!.members.size)
        val future = club.copy(members = club.members.map { it.copy(sentAtMillis = now + 30 * DAY_MS) })
        assertNull(Clubs.parse(Clubs.link(future, now), now))
        assertEquals("Wolves", Clubs.parse(Clubs.link(club.copy(name = "Wol\u202Eves\n"), now), now)!!.name)
    }

    @Test fun aFullClubStillFitsInAMessage() {
        val many = (1..50).map { CrewMember("É".repeat(24), 4000, Tier.LEGEND, 99_999, "memberid$it", week, 50, now - it * 60_000L) }
        val club = Clubs.create("É".repeat(24), anna, g(), now).copy(members = many)
        val read = Clubs.parse(Clubs.link(club, now), now)!!
        // Telegram cuts a message after 4096 letters. The newest lines are the ones that go.
        assertTrue(Clubs.message(club, now).length < 4096)
        assertTrue(read.members.size >= 12)
        assertEquals(many.take(read.members.size), read.members)
        // Ordinary names: more of them fit.
        val short = many.map { it.copy(name = "Youssef", elo = 1480) }
        assertEquals(Clubs.MAX_MEMBERS, Clubs.parse(Clubs.link(club.copy(members = short), now), now)!!.members.size)
        assertTrue(Clubs.join(g(), club, sara, now).second == Clubs.Outcome.FULL)
    }
}
