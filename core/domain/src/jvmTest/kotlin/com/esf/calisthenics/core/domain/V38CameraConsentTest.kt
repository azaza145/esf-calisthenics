package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.events.OwnEvents
import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.Athlete
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V38CameraConsentTest {
    private val now = 1_798_500_000_000L
    private val event = OwnEvents.enqueue(OwnEvents.create("Beach battle", AssessmentTest.PUSH_UPS, 7, Athlete("org", "Anna"), now), "Sara, Youssef")

    @Test fun nobodyIsFilmedWithoutAYes() {
        assertFalse(OwnEvents.mayFilm(event, "Sara"))
        val e = OwnEvents.camera(event, "Sara", true)
        assertTrue(OwnEvents.mayFilm(e, "Sara"))
        // One athlete's yes is not another's, nor a yes for another event.
        assertFalse(OwnEvents.mayFilm(e, "Youssef"))
        assertFalse(OwnEvents.mayFilm(OwnEvents.create("Other", AssessmentTest.PUSH_UPS, 7, Athlete("org", "Anna"), now + 1).copy(filmed = e.filmed), "Sara"))
    }

    @Test fun aYesCanBeTakenBack() {
        val yes = OwnEvents.camera(OwnEvents.camera(event, "Sara", true), "Sara", true)
        assertEquals(1, yes.filmed.size)
        assertEquals(event, OwnEvents.camera(yes, "Sara", false))
    }

    @Test fun theAnswerOutlivesTheResultButNeverTravels() {
        val e = OwnEvents.judge(OwnEvents.camera(event, "Sara", true), "Sara", 20, true, now + 1000)
        assertTrue(OwnEvents.mayFilm(e, "sara"))
        assertEquals(OwnEvents.link(e.copy(filmed = emptyList())), OwnEvents.link(e))
        assertTrue(OwnEvents.parse(OwnEvents.link(e))!!.filmed.isEmpty())
    }

    @Test fun aNoCountsTheSame() {
        val e = OwnEvents.judge(OwnEvents.camera(event, "Sara", false), "Sara", 20, false, now + 1000)
        assertEquals(20, OwnEvents.ranking(e).single().value)
    }
}
