package com.esf.calisthenics.core.domain

import com.esf.calisthenics.core.domain.events.GeoPoint
import com.esf.calisthenics.core.domain.events.MapArea
import com.esf.calisthenics.core.domain.events.OwnEvents
import com.esf.calisthenics.core.domain.events.Park
import com.esf.calisthenics.core.domain.events.WorldMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V25WorldMapTest {
    private val casa = GeoPoint(33.58321, -7.62014)

    @Test fun `the area sent to the map service is rounded and hides the exact place`() {
        val a = WorldMap.searchArea(MapArea(33.561, -7.648, 33.612, -7.59))!!
        assertEquals(MapArea(33.55, -7.65, 33.65, -7.55), a)
        assertEquals("the same after rounding", a, WorldMap.searchArea(a))
        assertTrue(WorldMap.query(a).contains("(33.55000,-7.65000,33.65000,-7.55000)"))
    }

    @Test fun `zoomed out too far or over the date line there is no search`() {
        assertNull(WorldMap.searchArea(MapArea(30.0, -10.0, 36.0, -2.0)))
        assertNull(WorldMap.searchArea(MapArea(-17.0, 179.9, -16.9, -179.9)))
    }

    @Test fun `equipment standing together is one park`() {
        val near = GeoPoint(casa.lat + 0.0002, casa.lon)
        val far = GeoPoint(casa.lat + 0.01, casa.lon)
        val parks = WorldMap.merge(listOf(Park("1", null, casa, listOf("Rings")), Park("2", "Parc Yasmina", near, listOf("Bars")), Park("3", null, far)))
        assertEquals(listOf("Parc Yasmina", "Workout park"), parks.map { it.title })
        assertEquals(listOf("Bars", "Rings"), parks.first().equipment)
    }

    @Test fun `a place from the map keeps its point in the event text`() {
        val s = WorldMap.spot("Parc (Yasmina)", casa)
        assertEquals("Parc Yasmina (33.58321, -7.62014)", s.name)
        assertEquals(casa, WorldMap.coordinates(s.name))
        assertEquals("Parc Yasmina", WorldMap.label(s.name))
        val long = WorldMap.spot("x".repeat(200), GeoPoint(-33.5, -170.123456))
        assertTrue(long.name.length <= OwnEvents.MAX_PLACE)
        assertEquals(-170.12346, WorldMap.coordinates(long.name)!!.lon, 1e-9)
        assertNull(WorldMap.coordinates("Parc de la Ligue Arabe, Casablanca"))
        assertNull(WorldMap.coordinates("Nowhere (95.0, 10.0)"))
        assertEquals("Casablanca beach", WorldMap.label("Casablanca beach"))
    }

    @Test fun `small numbers are written plainly`() {
        assertEquals("0.00004", WorldMap.number(0.00004))
        assertEquals("-0.50000", WorldMap.number(-0.5))
    }

    @Test fun `distances are honest about being approximate`() {
        assertEquals(1112.0, WorldMap.distance(casa, GeoPoint(casa.lat + 0.01, casa.lon)), 2.0)
        assertEquals("about 100 m", WorldMap.distanceText(12.0))
        assertEquals("about 3 km", WorldMap.distanceText(2_900.0))
    }
}
