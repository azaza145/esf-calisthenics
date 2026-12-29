package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.events.OwnEvents
import com.esf.calisthenics.core.domain.events.Sponsors
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.GrowthState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V37SponsorsTest {
    private val now = 1_798_500_000_000L
    private val organizer = Athlete("org", "Anna")
    private val event = OwnEvents.create("Beach battle", AssessmentTest.PUSH_UPS, 7, organizer, now)
    private fun sponsored() = event
        .let { Sponsors.add(it, true, "Example Shop", "Prizes", 150_050, now) }
        .let { Sponsors.add(it, true, "Example Shop", "T-shirts", 0, now) }
        .let { Sponsors.add(it, false, "City hall", "Rent", 40_000, now) }

    @Test fun theSumIsRight() {
        val b = sponsored().book!!
        assertEquals(listOf(150_050L, 40_000L, 110_050L), listOf(Sponsors.given(b), Sponsors.spent(b), Sponsors.left(b)))
        assertEquals("Sponsored by Example Shop", Sponsors.label(sponsored()))
        assertNull(Sponsors.label(event))
    }

    @Test fun aMistakeStaysVisibleButDoesNotCount() {
        val e = Sponsors.cancel(sponsored(), 2, "Paid by the city")
        assertEquals(3, e.book!!.lines.size)
        assertEquals(0L, Sponsors.spent(e.book!!))
        assertTrue("(cancelled: Paid by the city)" in Sponsors.report(e))
        // Not without a reason, and not twice.
        assertEquals(sponsored(), Sponsors.cancel(sponsored(), 2, " "))
        assertEquals(e, Sponsors.cancel(e, 2, "Other reason"))
    }

    @Test fun onlyTheOrganizerWrites() {
        val theirs = event.copy(mine = false)
        assertEquals(theirs, Sponsors.add(theirs, true, "Example Shop", "Prizes", 100, now))
    }

    @Test fun athletesReceiveTheWholeAccounts() {
        val e = sponsored()
        val athlete = Athlete("a", "Youssef")
        val read = OwnEvents.parse(OwnEvents.message(e, organizer, now))!!
        assertEquals(e.book, read.book)
        val joined = OwnEvents.receive(GrowthState(), OwnEvents.parse(OwnEvents.link(event))!!, athlete)
        assertNull(joined.ownEvents.single().book)
        val g = OwnEvents.receive(joined, read, athlete)
        assertEquals(e.book, g.ownEvents.single().book)
        // A message from another athlete carries no accounts, and doesn't change the ones here.
        val other = OwnEvents.parse(OwnEvents.link(g.ownEvents.single()))!!
        assertNull(other.book)
        assertEquals(e.book, OwnEvents.receive(g, other, athlete).ownEvents.single().book)
    }

    @Test fun halfOfTheAccountsIsNoAccounts() {
        val s = Sponsors.encode(sponsored().book!!)
        assertEquals(sponsored().book, Sponsors.decode(s))
        assertNull(Sponsors.decode("$s;1!zz"))
        assertNull(Sponsors.decode(s.replace("MAD", "XXX")))
    }

    @Test fun aFullBookStillTravels() {
        var e = event
        repeat(50) { e = Sponsors.add(e, true, "É".repeat(40), "É".repeat(60), 99_999_999, now) }
        assertEquals(Sponsors.MAX_LINES, e.book!!.lines.size)
        assertEquals(e.book, OwnEvents.parse(OwnEvents.link(e))!!.book)
    }

    @Test fun amounts() {
        assertEquals(150_050L, Sponsors.cents("1 500,5"))
        assertEquals(1200L, Sponsors.cents("12"))
        listOf("", "-5", "1.234", "abc", "99999999999").forEach { assertNull(it, Sponsors.cents(it)) }
        assertEquals("1 500.50 MAD", Sponsors.amount(150_050, "MAD"))
        assertEquals("-20 EUR", Sponsors.amount(-2000, "EUR"))
    }
}
