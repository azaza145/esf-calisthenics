package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.events.OwnEvents
import com.esf.calisthenics.core.domain.events.Sponsors
import com.esf.calisthenics.core.domain.growth.AthleteProjects
import com.esf.calisthenics.core.domain.growth.DAY_MS
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.AthleteProject
import com.esf.calisthenics.core.model.BodyProfile
import com.esf.calisthenics.core.model.CircuitMode
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.Tier
import com.esf.calisthenics.core.model.WorkoutRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V41AthleteFileTest {
    private val now = 1_798_500_000_000L
    private val a = Athlete("me", "Anna", workouts = listOf(3L, 10L, 90L).mapIndexed { i, d -> WorkoutRecord("w$i", "Strength", Tier.BEGINNER, CircuitMode.STRENGTH, 1.0, 80, 1000, 1000, now - d * DAY_MS) })
    private val p = AthleteProject(goal = "front_lever", about = "For the national cup.")
        .let { AthleteProjects.addCost(it, "Rings", 40_000) }.let { AthleteProjects.addCost(it, "Travel", 160_050) }

    // --- the athlete's file ---------------------------------------------------------------------

    @Test fun costsAndWhatIsStillMissing() {
        assertEquals(200_050L, AthleteProjects.needed(p))
        val helped = AthleteProjects.accounts(p) { Sponsors.add(it, true, "Example Shop", "Rings", 40_000, now) }
        assertEquals(160_050L, AthleteProjects.missing(helped))
        val more = AthleteProjects.accounts(helped) { Sponsors.add(it, true, "Example Shop", "Prize", 900_000, now) }
        assertEquals(0L, AthleteProjects.missing(more))
        // A cancelled gift covers nothing.
        assertEquals(200_050L, AthleteProjects.missing(AthleteProjects.accounts(helped) { Sponsors.cancel(it, 0, "Never arrived") }))
        assertEquals(p, AthleteProjects.addCost(p, " ", 100))
        assertEquals(p, AthleteProjects.addCost(p, "Free", 0))
    }

    @Test fun amountsNeverChangeTheirCurrency() {
        assertEquals("EUR", AthleteProjects.currency(AthleteProject(), "EUR").book.currency)
        assertEquals(p, AthleteProjects.currency(p, "EUR"))
        assertEquals(p, AthleteProjects.accounts(p) { Sponsors.currency(it, "EUR") })
    }

    @Test fun whatASponsorReads() {
        val text = AthleteProjects.report(a, p, now, "29 Dec 2026")
        for (part in listOf("GOAL: FRONT LEVER", "steps done", "For the national cup.", "2 in the last 4 weeks, 3 in all", "not checked yet", "Rings: 400 MAD", "Together: 2 000.50 MAD", "never moves money"))
            assertTrue("$part\n$text", part in text)
        assertFalse("ACCOUNTS" in text)
    }

    @Test fun neverAgeOrWeight() {
        val b = a.copy(body = BodyProfile(birthYear = 1961, heightCm = 187, weightKg = 93.0))
        assertEquals(AthleteProjects.report(a, p, now, "today"), AthleteProjects.report(b, p, now, "today"))
    }

    @Test fun aChildNeedsAParentsYes() {
        val child = a.copy(body = BodyProfile(birthYear = 2012))
        assertFalse(AthleteProjects.mayShare(child, p, 2026))
        assertTrue(AthleteProjects.mayShare(child, p.copy(guardianAgreed = true), 2026))
        assertTrue(AthleteProjects.mayShare(a, p, 2026))
        assertFalse(AthleteProjects.mayShare(a, AthleteProject(), 2026))
    }

    @Test fun everyGoalHasItsSteps() {
        val goals = AthleteProjects.goals(a)
        assertTrue(goals.size > 5)
        goals.forEach { g -> assertTrue(g.id, AthleteProjects.parts(a, AthleteProject(goal = g.id), now).first().lines.size > 2) }
    }

    // --- live video of an event -----------------------------------------------------------------

    private val event = OwnEvents.create("Beach battle", AssessmentTest.PUSH_UPS, 7, a, now)

    @Test fun onlyVideosFromKnownSites() {
        assertEquals("https://youtube.com/live/aB3_x-9?si=q1", OwnEvents.liveLink(" https://www.youtube.com/live/aB3_x-9?si=q1 "))
        assertEquals("https://youtube.com/watch?v=aB3&t=5", OwnEvents.liveLink("https://m.youtube.com/watch?v=aB3&t=5"))
        assertEquals("https://twitch.tv/anna", OwnEvents.liveLink("twitch.tv/anna"))
        for (bad in listOf("https://youtube.com/redirect?q=evil.example", "https://youtube.com.evil.example/live/a", "http://twitch.tv/a", "https://twitch.tv/", "javascript:alert(1)", "https://twitch.tv/a b", "https://kick.com/%2e%2e"))
            assertNull(bad, OwnEvents.liveLink(bad))
    }

    @Test fun theVideoTravelsWithTheInvitation() {
        val e = OwnEvents.live(event, "https://twitch.tv/anna")
        val friend = Athlete("f", "Youssef")
        val joined = OwnEvents.receive(GrowthState(), OwnEvents.parse(OwnEvents.link(event))!!, friend)
        assertNull(joined.ownEvents.single().live)
        val text = OwnEvents.message(e, a, now)
        assertTrue("Video: https://twitch.tv/anna" in text)
        val g = OwnEvents.receive(joined, OwnEvents.parse(text)!!, friend)
        assertEquals("https://twitch.tv/anna", g.ownEvents.single().live)
        // Another athlete can't change where people watch, and a wrong link changes nothing.
        assertEquals(g.ownEvents.single(), OwnEvents.live(g.ownEvents.single(), "https://twitch.tv/other"))
        assertEquals(e, OwnEvents.live(e, "https://evil.example"))
        assertNull(OwnEvents.live(e, "").live)
    }
}
