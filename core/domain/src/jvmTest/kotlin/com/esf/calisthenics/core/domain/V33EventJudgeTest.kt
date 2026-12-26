package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.events.OwnEvents
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.GrowthState
import com.esf.calisthenics.core.model.OwnEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The organizer's phone counts for every athlete of an event. */
class V33EventJudgeTest {
    private val now = 1_766_700_000_000L
    private val organizer = Athlete("org", "Omar")
    private val event = OwnEvents.create("Beach battle", AssessmentTest.PULL_UPS, 1, organizer, now)

    private fun OwnEvent.scores() = OwnEvents.ranking(this).map { it.name to it.value }

    @Test fun `a whole list of names waits in order, each name once`() {
        val e = OwnEvents.enqueue(OwnEvents.enqueue(event, "Sara\nYoussef, Adam;  Lina  B. "), "sara, Nora")
        assertEquals(listOf("Sara", "Youssef", "Adam", "Lina B.", "Nora"), e.queue)
        assertEquals(listOf("Youssef", "Adam", "Lina B.", "Nora", "Sara"), OwnEvents.later(e, "Sara").queue)
        assertEquals(listOf("Sara", "Adam", "Lina B.", "Nora"), OwnEvents.dequeue(e, "youssef").queue)
    }

    @Test fun `the best try of an athlete counts, whatever the capitals of the name`() {
        var e = OwnEvents.enqueue(event, "Sara, Adam")
        e = OwnEvents.judge(e, "Sara", 9, true, now + 1)
        assertEquals("judged athletes leave the list", listOf("Adam"), e.queue)
        e = OwnEvents.judge(e, "Adam", 11, true, now + 2)
        e = OwnEvents.judge(e, "SARA", 12, false, now + 3)
        e = OwnEvents.judge(e, "sara", 4, true, now + 4)
        assertEquals(listOf(12, 11), OwnEvents.ranking(e).map { it.value })
        assertTrue(e.results.all { it.judged })
        assertEquals(1, OwnEvents.rank(e, OwnEvents.guest(e, "Sara")))
    }

    @Test fun `no reps, no name or a finished event give no result`() {
        val e = OwnEvents.enqueue(event, "Sara")
        assertEquals(emptyList<Any>(), OwnEvents.judge(e, "Sara", 0, true, now).results)
        assertEquals("the turn is over all the same", emptyList<String>(), OwnEvents.judge(e, "Sara", 0, true, now).queue)
        assertEquals(e, OwnEvents.judge(e, "  ", 5, true, now))
        assertEquals(e, OwnEvents.judge(e, "Sara", 5, true, event.endsAtMillis))
    }

    @Test fun `a banned athlete stays out`() {
        val e = OwnEvents.judge(event, "Sara", 9, true, now)
        val out = OwnEvents.ban(e, OwnEvents.guest(e, "Sara"))
        assertEquals(emptyList<Any>(), OwnEvents.judge(out, "Sara", 20, true, now + 1).results)
    }

    @Test fun `the athletes get the ranking with what the judge counted`() {
        val e = OwnEvents.judge(OwnEvents.judge(event, "Sara", 9, true, now), "Adam", 7, false, now)
        val got = OwnEvents.receive(GrowthState(), OwnEvents.parse("Look " + OwnEvents.link(OwnEvents.enqueue(e, "Nora")))!!, null).ownEvents.single()
        assertEquals(e.scores(), got.scores())
        assertEquals(listOf(true, true), OwnEvents.ranking(got).map { it.judged })
        assertEquals(listOf(true, false), OwnEvents.ranking(got).map { it.measured })
        assertEquals("the waiting list stays with the organizer", emptyList<String>(), got.queue)
    }

    @Test fun `only the organizer's phone can say judged`() {
        val friend = Athlete("friend", "Fatima")
        val here = OwnEvents.receive(GrowthState(), OwnEvents.parse(OwnEvents.link(event))!!, friend).ownEvents.single()
        val forged = OwnEvents.record(here, friend, 30, true, now + 5).let { x -> x.copy(results = x.results.map { it.copy(judged = true) }) }
        val back = OwnEvents.receive(OwnEvents.save(GrowthState(), event), OwnEvents.parse(OwnEvents.link(forged))!!, organizer).ownEvents.single()
        assertEquals(listOf("Fatima" to 30), back.scores())
        assertFalse(back.results.single().judged)
        assertTrue(back.results.single().measured)
    }

    @Test fun `an event with 120 athletes keeps them all, a message carries the first 40`() {
        var e = event
        for (i in 1..120) e = OwnEvents.judge(e, "Athlete $i", i, true, now)
        assertEquals(120, e.results.size)
        val sent = OwnEvents.parse(OwnEvents.link(e))!!
        assertEquals((120 downTo 81).toList(), OwnEvents.ranking(sent).map { it.value })
    }
}
