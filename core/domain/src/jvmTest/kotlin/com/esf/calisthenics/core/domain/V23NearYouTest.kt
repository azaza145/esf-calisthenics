package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.events.NearYou
import com.esf.calisthenics.core.domain.events.OwnEvents
import com.esf.calisthenics.core.model.GrowthState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V23NearYouTest {
    @Test fun `searches use the city, or the area the phone knows`() {
        assertEquals("street workout park Casablanca", NearYou.mapQuery(NearYou.Place.PARK, "  Casablanca\n"))
        assertEquals("street workout park", NearYou.mapQuery(NearYou.Place.PARK, " "))
        NearYou.Web.entries.forEach { w ->
            assertTrue(w.query("Rabat").endsWith(" Rabat"))
            assertEquals(!w.query("").startsWith("site:"), w.query("").endsWith("near me"))
        }
    }

    @Test fun `a place shared from Google Maps keeps its name and link`() {
        val s = NearYou.spot("Parc de la Ligue Arabe\nBd Moulay Youssef, Casablanca\nhttps://maps.app.goo.gl/Ab12?g_st=ac", "Casablanca")!!
        assertEquals("Parc de la Ligue Arabe, Casablanca", s.name)
        assertEquals("https://maps.app.goo.gl/Ab12?g_st=ac", s.link)
        assertEquals("Casablanca beach", NearYou.spot("Casablanca beach", "casablanca")!!.name)
    }

    @Test fun `other links are dropped and a bare link has no name`() {
        val s = NearYou.spot("Beach bars https://evil.example/maps.app.goo.gl/x")!!
        assertEquals("Beach bars", s.name)
        assertNull(s.link)
        assertNull(NearYou.spot("https://maps.app.goo.gl/Ab12"))
        assertNull(NearYou.spot(" \n "))
        assertNull(NearYou.spot("Bars https://www.google.com.evil.example/maps/x")!!.link)
    }

    @Test fun `spots fit in an event, don't repeat, and stop at the limit`() {
        val long = NearYou.spot("x".repeat(200), "Casablanca")!!
        assertTrue(long.name.length <= OwnEvents.MAX_PLACE)
        var g = GrowthState()
        repeat(NearYou.MAX_SPOTS + 5) { i -> g = NearYou.save(g, NearYou.spot("Park $i")!!) }
        assertEquals(NearYou.MAX_SPOTS, g.spots.size)
        g = NearYou.save(g, NearYou.spot("PARK 20")!!)
        assertEquals(NearYou.MAX_SPOTS, g.spots.size)
        assertEquals("PARK 20", g.spots.first().name)
        assertEquals(NearYou.MAX_SPOTS - 1, NearYou.remove(g, g.spots.first().id).spots.size)
    }
}
