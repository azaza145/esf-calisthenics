package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.domain.growth.Friends
import com.esf.calisthenics.core.domain.growth.Weekly
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Crew
import com.esf.calisthenics.core.model.CrewMember
import com.esf.calisthenics.core.model.FeedItem
import com.esf.calisthenics.core.model.FeedKind
import com.esf.calisthenics.core.model.Friend
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.Tier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V36FriendsTest {
    private val now = 1_798_500_000_000L / 60_000 * 60_000
    private val me = Athlete("me", "Anna")
    private fun training(title: String, at: Long) = FeedItem(FeedKind.TRAINING, title, 100, at, 80)
    private fun friend(sent: Long = now, items: List<FeedItem> = listOf(training("Strength", now - 3_600_000)), week: Long = Weekly.weekIndex(now / DAY_MS), score: Int = 42) =
        Friend(Friends.idOf(Athlete("other", "Youssef")), "Youssef", Tier.ADVANCED, 1480, 12, week, score, items, sent)

    @Test fun aLinkBringsEverythingBack() {
        val f = friend(items = listOf(training("Push & Pull ~ 100% ! é", now - 60_000), FeedItem(FeedKind.SKILL, "Muscle-up", 3, now - DAY_MS)))
        assertEquals(f, Friends.parse("Hey! " + Friends.message(f) + "\nsee you", now))
    }

    @Test fun nonsenseIsRefused() {
        val link = Friends.link(friend())
        assertNull(Friends.parse("hello", now))
        assertNull(Friends.parse("esf://friend?", now))
        assertNull(Friends.parse(link.replace("e=1480", "e=99999"), now))
        assertNull(Friends.parse(link.replace("t=2", "t=9"), now))
        assertNull(Friends.parse(link + "x".repeat(5000), now))
        // News from the future would never be replaced.
        assertNull(Friends.parse(Friends.link(friend(sent = now + 30 * DAY_MS)), now))
        // A broken line of the feed is left out, the rest stays.
        assertEquals(1, Friends.parse("$link~9!zz!1!1!x~0", now)!!.items.size)
    }

    @Test fun namesCannotHideText() {
        val f = Friends.parse(Friends.link(friend().copy(name = "Yous\u202Esef\n\u200B")), now)!!
        assertEquals("Youssef", f.name)
    }

    @Test fun newerNewsReplacesOlderAndKeepsWhatCameBefore() {
        val old = friend(sent = now - DAY_MS, items = listOf(training("Monday", now - 2 * DAY_MS)))
        val (g1, first) = Friends.receive(GrowthState(), old, me)
        assertEquals(Friends.Outcome.NEW, first)
        val (g2, second) = Friends.receive(g1, friend(items = listOf(training("Tuesday", now - 3_600_000))), me)
        assertEquals(Friends.Outcome.UPDATED, second)
        assertEquals(listOf("Tuesday", "Monday"), g2.friends.single().items.map { it.title })
        val (g3, third) = Friends.receive(g2, old, me)
        assertEquals(Friends.Outcome.ALREADY_SEEN, third)
        assertEquals(g2, g3)
    }

    @Test fun nobodyFollowsThemselvesOrTooMany() {
        assertEquals(Friends.Outcome.YOURSELF, Friends.receive(GrowthState(), Friends.me(me, GrowthState(), now), me).second)
        val full = GrowthState(friends = (1..Friends.MAX_FRIENDS).map { friend().copy(id = "friend$it") })
        assertEquals(Friends.Outcome.FULL, Friends.receive(full, friend(), me).second)
    }

    @Test fun theWeekOnlyComparesResultsOfThisWeek() {
        val week = Weekly.weekIndex(now / DAY_MS)
        val g = GrowthState(weekly = mapOf(week to 30), friends = listOf(friend(), friend(week = week - 1, score = 900).copy(id = "late", name = "Late")))
        assertEquals(listOf("Youssef", "Anna"), Friends.week(me, g, now).map { it.name })
    }

    @Test fun newsBringsTheCrewUpToDate() {
        val g = GrowthState(crew = Crew("Wolves", "ABC234", listOf(CrewMember("Anna", 1000, Tier.BEGINNER), CrewMember("Youssef", 1000, Tier.BEGINNER))))
        val member = Friends.receive(g, friend(), me).first.crew!!.members.last()
        assertEquals(CrewMember("Youssef", 1480, Tier.ADVANCED, 42, friend().id, Weekly.weekIndex(now / DAY_MS), 1, now), member)
    }

    @Test fun newsNeverTouchesTheAthletesOwnProgress() {
        val g = GrowthState(gems = 7, weekly = mapOf(1L to 5))
        assertEquals(g, Friends.receive(g, friend(), me).first.copy(friends = emptyList()))
    }

    @Test fun theLinkStaysOneMessage() {
        val long = friend(items = (1..20).map { training("É".repeat(40), now - it * 60_000L) })
        val link = Friends.link(long)
        assertTrue("${link.length}", link.length < 3000)
        assertEquals(Friends.SENT_ITEMS, Friends.parse(link, now)!!.items.size)
    }
}
